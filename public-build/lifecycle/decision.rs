// Original Project Lumos generic-host entry: keep previous ABI intact.
// No startup environment writes, no CPU placement; only decisions.
use super::{Input, Output, State, FRESH, PAUSED, runtime013};
use std::sync::Mutex;

static GENERIC: Mutex<State> = Mutex::new(State::new());

#[no_mangle]
pub extern "C" fn lumos013_decision_abi() -> u32 { 0x000d_0001 }

/// # Safety
/// Non-null pointers must refer to properly aligned C ABI structs.
#[no_mangle]
pub unsafe extern "C" fn lumos013_decision_step(input: *const Input, output: *mut Output) -> i32 {
    let (Some(i), false) = (input.as_ref(), output.is_null()) else { return 0 };
    let Ok(mut state) = GENERIC.try_lock() else { return 0 };
    let valid = (i.flags & (FRESH | PAUSED)) == FRESH && i.frame_us > 0 &&
        i.mem_mib > 0 && (4_000..=200_000).contains(&i.target_us);
    let sanitized = if valid { *i } else { Input { flags: 0, ..*i } };
    if !valid { *state = State::new(); }
    let mut recommendation = state.step(&sanitized);
    // The public host already has its own memory and priority gate.
    // Its admission is never relaxed. The new gate consumes ONLY the extra
    // bounded Rust013 pressure advice, not 007's potentially unbounded block.
    recommendation.prefetch = 1;
    runtime013::adjust(&sanitized, &mut recommendation);
    if !valid {
        *state = State::new();
        recommendation = Output { prune_ms: 0, prefetch: 1, memory: 0, late: 0 };
    }
    output.write(recommendation);
    1
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn generic_decision_is_neutral_on_pause_and_invalid() {
        let mut out = Output { prune_ms: 99, prefetch: 99, memory: 99, late: 99 };
        let mut i = Input { target_us: 33333, frame_us: 50000, mem_mib: 4000, flags: FRESH };
        assert_eq!(lumos013_decision_abi(), 0x000d_0001);
        assert_eq!(unsafe { lumos013_decision_step(std::ptr::null(), &mut out) }, 0);
        for _ in 0..3 { assert_eq!(unsafe { lumos013_decision_step(&i, &mut out) }, 1); }
        assert_eq!((out.prune_ms, out.late), (2, 1));
        i.flags |= PAUSED;
        assert_eq!(unsafe { lumos013_decision_step(&i, &mut out) }, 1);
        assert_eq!((out.prune_ms, out.prefetch, out.late), (0, 1, 0));
        i.flags = FRESH;
        assert_eq!(unsafe { lumos013_decision_step(&i, &mut out) }, 1);
        assert_eq!((out.prune_ms, out.late), (4, 0));
        i.mem_mib = 0;
        assert_eq!(unsafe { lumos013_decision_step(&i, &mut out) }, 1);
        assert_eq!((out.prune_ms, out.prefetch), (0, 1));
    }
}
