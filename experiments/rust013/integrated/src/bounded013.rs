//! Time-bounded experimental advisory. Does not write settings or interrupt
//! existing work. The underlying detector is unchanged.
#[path = "pressure013.rs"]
pub mod pressure013;
use pressure013::{Advice, Guard, Sample};

const LEASE_MS: u64 = 6_000;
const COOLDOWN_MS: u64 = 24_000;

#[derive(Default)]
pub struct BoundedGuard {
    detector: Guard,
    last_time: Option<u64>,
    lease_until: Option<u64>,
    cooldown_until: u64,
}

impl BoundedGuard {
    /// Called on each valid observation; an integrator must also check the
    /// deadline itself before each new speculative admission, so a late
    /// sampling thread cannot extend the lease indefinitely.
    pub fn update(&mut self, sample: Sample) -> Advice {
        let now = sample.elapsed_ms;
        if self.last_time.is_some_and(|last| now < last) {
            *self = Self::default();
        }
        self.last_time = Some(now);
        let raw = self.detector.update(sample);
        if let Some(until) = self.lease_until {
            if raw != Advice::DeferSpeculative || now >= until {
                self.lease_until = None;
                self.cooldown_until = now.saturating_add(COOLDOWN_MS);
            }
        }
        if self.lease_until.is_none()
            && raw == Advice::DeferSpeculative
            && now >= self.cooldown_until
        {
            self.lease_until = Some(now.saturating_add(LEASE_MS));
        }
        self.advice_at(now)
    }

    /// The time source must be the same monotonic clock as Sample.elapsed_ms.
    /// If the deadline expired or the clock went backwards, retain the
    /// existing policy rather than continuing the experimental restriction.
    pub fn advice_at(&self, now: u64) -> Advice {
        if self.last_time.is_some_and(|t| now >= t)
            && self.lease_until.is_some_and(|t| now < t)
        { Advice::DeferSpeculative }
        else { Advice::Unchanged }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    fn high(t: u64) -> Sample {
        Sample { elapsed_ms: t * 1000, major_faults: t * 100,
                 available_mib: 1500, active: true }
    }
    #[test]
    fn lease_is_six_seconds_and_never_renewed_in_cooldown() {
        let mut g = BoundedGuard::default();
        for t in 0..3 { assert_eq!(g.update(high(t)), Advice::Unchanged); }
        assert_eq!(g.update(high(3)), Advice::DeferSpeculative);
        assert_eq!(g.advice_at(8999), Advice::DeferSpeculative);
        assert_eq!(g.advice_at(9000), Advice::Unchanged);
        for t in 4..9 { assert_eq!(g.update(high(t)), Advice::DeferSpeculative); }
        for t in 9..33 { assert_eq!(g.update(high(t)), Advice::Unchanged); }
        assert_eq!(g.update(high(33)), Advice::DeferSpeculative);
    }
    #[test]
    fn pause_cancels_and_clock_reset_is_safe() {
        let mut g = BoundedGuard::default();
        for t in 0..4 { g.update(high(t)); }
        assert_eq!(g.update(Sample { active: false, ..high(4) }), Advice::Unchanged);
        for t in 5..15 { assert_eq!(g.update(high(t)), Advice::Unchanged); }
        assert_eq!(g.update(high(1)), Advice::Unchanged);
    }
    #[test]
    fn deadline_is_checked_even_without_new_sample() {
        let mut g = BoundedGuard::default();
        for t in 0..4 { g.update(high(t)); }
        assert_eq!(g.advice_at(2999), Advice::Unchanged);
        assert_eq!(g.advice_at(9000), Advice::Unchanged);
        assert_eq!(g.update(high(20)), Advice::Unchanged);
    }
}
