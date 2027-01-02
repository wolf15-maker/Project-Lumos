//! Project Lumos — Rust 007: decide dois ajustes "live" do host a cada segundo.
//! `policy006` é a fonte 006 original, preservada com as mesmas exportações.
//! A média de quadro do host cobre 1 s, portanto não alimenta `lumos006_frame`,
//! que espera intervalos individuais.
mod policy006;
mod cpu008;
mod runtime013;
#[cfg(any(target_os = "android", test))]
mod profile012;
pub use policy006::*;

use std::sync::Mutex;

const ABI: u32 = 0x0007_0001;
pub const FRESH: u32 = 1; // frame_us é uma medição válida
pub const PAUSED: u32 = 2;

#[repr(C)]
#[derive(Clone, Copy, Default)]
pub struct Input {
    pub frame_us: u32,  // média do último segundo
    pub target_us: u32, // período desejado (33333 = 30 FPS)
    pub mem_mib: u32,   // MemAvailable; 0 = desconhecida
    pub flags: u32,
}

#[repr(C)]
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct Output {
    pub prune_ms: u32, // DM_VK_PRUNE_MS (0 = tudo de uma vez, padrão do host)
    pub prefetch: u32, // DM_VK_PSO_PREFETCH
    pub memory: u32,   // 0 normal, 1 baixa, 2 crítica
    pub late: u32,     // 1 = atraso sustentado
}

struct State { memory: u32, late: bool, late_n: u32, good_n: u32 }

impl State {
    const fn new() -> Self { Self { memory: 0, late: false, late_n: 0, good_n: 0 } }

    fn step(&mut self, i: &Input) -> Output {
        // Entrada e saída em limites diferentes evitam alternância.
        if i.mem_mib != 0 {
            self.memory = match (self.memory, i.mem_mib) {
                (_, m) if m < 768 => 2,
                (2, m) if m < 1024 => 2,
                (_, m) if m < 1536 => 1,
                (1 | 2, m) if m < 1792 => 1,
                _ => 0,
            };
        }
        let valid = i.flags & FRESH != 0 && i.flags & PAUSED == 0
            && i.frame_us > 0 && (4_000..=200_000).contains(&i.target_us);
        if valid {
            if i.frame_us > i.target_us + (i.target_us / 8).max(3_000) {
                self.good_n = 0;
                self.late_n = (self.late_n + 1).min(3);
                if self.late_n == 3 { self.late = true; }
            } else {
                self.late_n = 0;
                self.good_n = (self.good_n + 1).min(6);
                if self.good_n == 6 { self.late = false; }
            }
        } else {
            self.late_n = 0;
            self.good_n = 0;
        }
        // Em memória crítica vale liberar tudo já (comportamento original do
        // host) e parar a compilação especulativa. Atraso sozinho não a
        // desliga: o host descarta o item, e ele voltaria como travamento.
        let critical = self.memory == 2;
        Output {
            prune_ms: if critical { 0 } else if self.late { 2 } else { 4 },
            prefetch: !critical as u32,
            memory: self.memory,
            late: self.late as u32,
        }
    }
}

static STATE: Mutex<State> = Mutex::new(State::new());

#[no_mangle]
pub extern "C" fn lumos007_abi() -> u32 {
    // The existing launcher checks this ABI after importing its environment
    // and before starting the native host. No per-frame environment changes.
    #[cfg(target_os = "android")]
    profile012::install();
    ABI
}

/// Retorna 1 se `out` foi preenchido, 0 caso contrário.
///
/// # Safety
/// `input` e `out` devem ser nulos ou apontar para estruturas válidas.
#[no_mangle]
pub unsafe extern "C" fn lumos007_step(input: *const Input, out: *mut Output) -> i32 {
    let (Some(i), false) = (input.as_ref(), out.is_null()) else { return 0 };
    let Ok(mut s) = STATE.try_lock() else { return 0 };
    let mut recommendation = s.step(i);
    drop(s);  // 007 and 008 remain independent.
    runtime013::adjust(i, &mut recommendation);
    out.write(recommendation);
    cpu008::tick(i);
    1
}

#[cfg(test)]
mod tests {
    use super::*;
    fn inp(frame_us: u32, mem_mib: u32) -> Input {
        Input { frame_us, target_us: 33_333, mem_mib, flags: FRESH }
    }
    #[test] fn healthy() {
        let mut s = State::new();
        for _ in 0..50 { assert_eq!(s.step(&inp(33_400, 4000)), Output { prune_ms: 4, prefetch: 1, memory: 0, late: 0 }); }
    }
    #[test] fn late_needs_three_and_recovers_after_six() {
        let mut s = State::new();
        assert_eq!(s.step(&inp(45_000, 4000)).late, 0);
        assert_eq!(s.step(&inp(45_000, 4000)).late, 0);
        let o = s.step(&inp(45_000, 4000));
        assert_eq!((o.late, o.prune_ms, o.prefetch), (1, 2, 1));
        for _ in 0..5 { assert_eq!(s.step(&inp(33_300, 4000)).late, 1); }
        assert_eq!(s.step(&inp(33_300, 4000)).late, 0);
    }
    #[test] fn memory_hysteresis() {
        let mut s = State::new();
        let mut m = |v| s.step(&inp(33_300, v)).memory;
        assert_eq!([m(2000), m(1535), m(1700), m(1792), m(767), m(1000), m(1024), m(0), m(4000)],
                   [0, 1, 1, 0, 2, 2, 1, 1, 0]);
    }
    #[test] fn critical_uses_host_default_prune() {
        let mut s = State::new();
        let o = s.step(&inp(33_300, 500));
        assert_eq!((o.prune_ms, o.prefetch), (0, 0));
    }
    #[test] fn paused_or_stale_never_late() {
        let mut s = State::new();
        for f in [0, PAUSED | FRESH] {
            for _ in 0..10 { assert_eq!(s.step(&Input { flags: f, ..inp(90_000, 4000) }).late, 0); }
        }
    }
    #[test] fn null_is_refused() {
        assert_eq!(unsafe { lumos007_step(std::ptr::null(), std::ptr::null_mut()) }, 0);
    }
}
