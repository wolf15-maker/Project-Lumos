//! Experimental, standalone admission guard. No files, environment values,
//! GPU memory, or process settings are modified by this module.
//! The host supplies monotonically timed, process-local major page-fault
//! counts and system MemAvailable. These are observations, not GPU timing.

#[derive(Clone, Copy, Debug)]
pub struct Sample {
    pub elapsed_ms: u64,
    pub major_faults: u64, // cumulative counter of THIS process
    pub available_mib: u32, // 0 means unknown
    pub active: bool,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Advice {
    Unchanged,
    DeferSpeculative,
}

#[derive(Default, Debug)]
pub struct Guard {
    last: Option<Sample>,
    high: u8,
    quiet: u8,
    deferred: bool,
}

impl Guard {
    /// Conservative pilot thresholds, not calibrated against complete
    /// per-second samples yet. Never overrides the caller's own restrictions.
    pub fn update(&mut self, sample: Sample) -> Advice {
        if !sample.active || sample.available_mib == 0 {
            *self = Self::default();
            return Advice::Unchanged;
        }
        let Some(previous) = self.last.replace(sample) else {
            return Advice::Unchanged;
        };
        let Some(dt) = sample.elapsed_ms.checked_sub(previous.elapsed_ms) else {
            self.reset_to(sample);
            return Advice::Unchanged;
        };
        let Some(df) = sample.major_faults.checked_sub(previous.major_faults) else {
            self.reset_to(sample);
            return Advice::Unchanged;
        };
        if !(500..=2500).contains(&dt) {
            self.reset_to(sample);
            return Advice::Unchanged;
        }
        let rate = u128::from(df) * 1000 / u128::from(dt);
        let high = sample.available_mib < 1800 && rate >= 64;
        let quiet = sample.available_mib >= 1200 && rate <= 8;
        if !self.deferred {
            self.high = if high { self.high.saturating_add(1) } else { 0 };
            if self.high >= 3 {
                self.deferred = true;
                self.quiet = 0;
            }
        } else {
            self.quiet = if quiet { self.quiet.saturating_add(1) } else { 0 };
            if self.quiet >= 10 {
                self.deferred = false;
                self.high = 0;
                self.quiet = 0;
            }
        }
        if self.deferred { Advice::DeferSpeculative } else { Advice::Unchanged }
    }

    fn reset_to(&mut self, sample: Sample) {
        *self = Self { last: Some(sample), ..Self::default() };
    }
}

/// This can only withhold *new speculative work*; never re-enable work
/// forbidden by the existing policy and never interrupt required work.
pub fn admit_speculative(existing_allows: bool, advice: Advice) -> bool {
    existing_allows && advice == Advice::Unchanged
}

/// Reads field 12 (majflt) of /proc/self/stat-like text. The command name
/// may contain spaces or parentheses. No file is opened here.
pub fn parse_major_faults(stat: &str) -> Option<u64> {
    stat.rsplit_once(')')?.1.split_whitespace().nth(9)?.parse().ok()
}

#[cfg(test)]
mod tests {
    use super::*;
    fn sample(sec: u64, faults: u64, mem: u32) -> Sample {
        Sample { elapsed_ms: sec * 1000, major_faults: faults,
                 available_mib: mem, active: true }
    }

    #[test]
    fn stable_low_memory_is_not_enough_to_defer() {
        let mut g = Guard::default();
        for i in 0..100 {
            assert_eq!(g.update(sample(i, i * 2, 1500)), Advice::Unchanged);
        }
    }

    #[test]
    fn transient_fault_spike_does_not_defer() {
        let mut g = Guard::default();
        for (i, f) in [0, 1000, 1001, 1002, 1003].into_iter().enumerate() {
            assert_eq!(g.update(sample(i as u64, f, 1500)), Advice::Unchanged);
        }
    }

    #[test]
    fn persistent_spikes_defer_and_quiet_recovers() {
        let mut g = Guard::default();
        for i in 0..3 {
            assert_eq!(g.update(sample(i, i * 100, 1600)), Advice::Unchanged);
        }
        assert_eq!(g.update(sample(3, 300, 1600)), Advice::DeferSpeculative);
        for i in 4..13 {
            assert_eq!(g.update(sample(i, 300 + i, 1600)), Advice::DeferSpeculative);
        }
        // first recovery sample has delta 4; each sample thereafter delta 1
        assert_eq!(g.update(sample(13, 313, 1600)), Advice::Unchanged);
    }

    #[test]
    fn ample_memory_and_many_faults_are_not_enough() {
        let mut g = Guard::default();
        for i in 0..20 {
            assert_eq!(g.update(sample(i, i * 1000, 3000)), Advice::Unchanged);
        }
    }

    #[test]
    fn stale_reset_paused_and_unknown_fail_open_to_existing_policy() {
        let mut g = Guard::default();
        for i in 0..4 { g.update(sample(i, i * 100, 1500)); }
        assert_eq!(g.update(sample(20, 99999, 1500)), Advice::Unchanged);
        assert_eq!(g.update(sample(21, 0, 1500)), Advice::Unchanged);
        assert_eq!(g.update(Sample { active: false, ..sample(22, 500, 1500) }), Advice::Unchanged);
        assert_eq!(g.update(sample(23, 600, 0)), Advice::Unchanged);
    }

    #[test]
    fn no_override_of_existing_policy() {
        for a in [Advice::Unchanged, Advice::DeferSpeculative] {
            assert!(!admit_speculative(false, a));
        }
        assert!(admit_speculative(true, Advice::Unchanged));
        assert!(!admit_speculative(true, Advice::DeferSpeculative));
    }

    #[test]
    fn stat_handles_parentheses_and_invalid_inputs() {
        assert_eq!(parse_major_faults("123 (worker ) name) S 0 0 0 0 0 0 10 0 456 0"), Some(456));
        assert_eq!(parse_major_faults("invalid"), None);
        assert_eq!(parse_major_faults("1 (x) S 0 0 0 0 0 0 10 0 bad"), None);
    }
}
