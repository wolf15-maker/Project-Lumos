// Host admission policy, inspired by the bounded hysteresis in lab 005.
// Frame delivery intervals are not GPU work time; do not interpret them as slack.
use std::sync::{Mutex, atomic::{AtomicU64, Ordering::Relaxed}};
const MS: u64 = 1_000_000;
const ABI: u32 = 0x0006_0001;
#[derive(Clone, Copy)]
struct Policy {
    last_ns: u64,
    target_ns: u64,
    pressure: u32,
    good: u32,
}
impl Policy {
    const fn new() -> Self { Self { last_ns: 0, target_ns: 0, pressure: 0, good: 0 } }
    fn sample(&mut self, now: u64, target: u64) -> bool {
        if !(4*MS..=200*MS).contains(&target) || now == 0 {
            *self = Self::new(); return false;
        }
        let dt = now.saturating_sub(self.last_ns);
        let changed = self.target_ns.abs_diff(target) > target / 10;
        if self.last_ns == 0 || now <= self.last_ns || dt > 500*MS || changed {
            *self = Self { last_ns: now, target_ns: target, ..Self::new() };
            return false;
        }
        self.last_ns = now;
        self.target_ns = target;
        // Allow paced-frame jitter. Sustained misses reduce speculative admission;
        // six healthy intervals recover one step; never infer idle GPU time.
        if dt > target + (target / 8).max(3*MS) {
            self.pressure = (self.pressure + 1).min(3);
            self.good = 0;
            true
        } else {
            self.good += 1;
            if self.good >= 6 {
                self.pressure = self.pressure.saturating_sub(1);
                self.good = 0;
            }
            false
        }
    }
    fn delay(&self, now: u64, available_mib: u64) -> u32 {
        let fresh = self.last_ns != 0 && now >= self.last_ns && now-self.last_ns <= 500*MS;
        let frame = if fresh { [0, 8, 16, 32][self.pressure.min(3) as usize] } else { 0 };
        // Unknown memory remains under the host's original guard.
        let memory = if available_mib == 0 { 0 } else if available_mib < 768 { 40 }
            else if available_mib < 1536 { 16 } else { 0 };
        frame.max(memory).min(40)
    }
}
static STATE: Mutex<Policy> = Mutex::new(Policy::new());
static FRAMES: AtomicU64 = AtomicU64::new(0);
static LATE: AtomicU64 = AtomicU64::new(0);
static RECOMMEND: AtomicU64 = AtomicU64::new(0);
#[no_mangle]
pub extern "C" fn lumos006_abi() -> u32 { ABI }
#[no_mangle]
pub extern "C" fn lumos006_frame(now_ns: u64, target_ns: u64) {
    // The render thread never waits for policy state.
    if let Ok(mut p) = STATE.try_lock() {
        FRAMES.fetch_add(1, Relaxed);
        if p.sample(now_ns, target_ns) { LATE.fetch_add(1, Relaxed); }
    }
}
#[no_mangle]
pub extern "C" fn lumos006_delay_ms(now_ns: u64, available_mib: u64) -> u32 {
    let delay = STATE.try_lock().map(|p| p.delay(now_ns, available_mib)).unwrap_or(0);
    if delay > 0 { RECOMMEND.fetch_add(1, Relaxed); }
    delay
}
#[no_mangle]
pub extern "C" fn lumos006_stat(which: u32) -> u64 {
    match which { 0 => FRAMES.load(Relaxed), 1 => LATE.load(Relaxed),
                  2 => RECOMMEND.load(Relaxed), _ => 0 }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn stable_frames_do_not_delay() {
        let mut p = Policy::new();
        for i in 1..100 { p.sample(i * 33 * MS, 33*MS); }
        assert_eq!(p.delay(99*33*MS, 4096), 0);
    }
    #[test] fn sustained_late_recovery() {
        let mut p = Policy::new();
        for i in 1..5 { p.sample(i*50*MS, 33*MS); }
        assert_eq!(p.delay(200*MS, 4096), 32);
        for i in 1..=18 { p.sample((200+i*33)*MS, 33*MS); }
        assert_eq!(p.delay(794*MS, 4096), 0);
    }
    #[test] fn stale_or_changed_period_resets() {
        let mut p = Policy::new();
        p.sample(50*MS, 33*MS); p.sample(100*MS, 33*MS);
        assert_eq!(p.delay(601*MS, 4096), 0);
        p.sample(116*MS, 16*MS);
        assert_eq!(p.delay(116*MS, 4096), 0);
        p.sample(120*MS, 0);
        assert_eq!(p.delay(120*MS, 4096), 0);
    }
    #[test] fn memory_bounded_and_unknown() {
        let p = Policy::new();
        assert_eq!(p.delay(1, 0), 0);
        assert_eq!(p.delay(1, 768), 16);
        assert_eq!(p.delay(1, 767), 40);
        assert_eq!(p.delay(1, 1536), 0);
        assert_eq!(p.delay(1, u64::MAX), 0);
    }
}
