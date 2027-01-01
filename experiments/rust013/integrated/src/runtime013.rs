//! Experimental integration with the existing one-second policy bridge.
//! Only a recommendation for NEW speculative work is affected. The existing
//! bridge owns actual environment updates and the user's overrides.
use crate::{Input, Output};
#[path = "bounded013.rs"]
mod bounded013;
use bounded013::pressure013::{admit_speculative, Advice};

fn combine(output: &mut Output, advice: Advice) {
    if !admit_speculative(output.prefetch != 0, advice) {
        output.prefetch = 0;
    }
}
#[cfg(target_os = "android")]
mod android {
    use super::*;
    use bounded013::{BoundedGuard, pressure013::{parse_major_faults, Sample}};
    use crate::{FRESH, PAUSED};
    use std::{ffi::{c_char,c_int,CString},fs,sync::{Mutex,OnceLock},time::Instant};
    #[link(name="log")]
    extern "C" {
        fn __android_log_write(prio: c_int, tag: *const c_char, text: *const c_char) -> c_int;
    }
    fn log(s: &str) {
        if let Ok(c) = CString::new(format!("[lumos013] {s}")) {
            unsafe { __android_log_write(4,b"nxnative\0".as_ptr().cast(),c.as_ptr()); }
        }
    }
    struct Runtime {
        guard: BoundedGuard,
        mark: Instant,
        last: Advice,
        samples: u32,
        disabled: bool,
    }
    impl Runtime {
        fn new() -> Self {
            let disabled=std::env::var("LUMOS013").ok().as_deref()==Some("0");
            log(if disabled {"experimental desativado"} else {"experimental pronto; altera somente recomendacao de prefetch; intervalo nominal 6s, cooldown 24s"});
            Self { guard:BoundedGuard::default(),mark:Instant::now(),last:Advice::Unchanged,samples:0,disabled }
        }
        fn adjust(&mut self, i:&Input, o:&mut Output) {
            if self.disabled { return; }
            self.samples=self.samples.wrapping_add(1);
            let ms=self.mark.elapsed().as_millis().min(u128::from(u64::MAX)) as u64;
            let active=i.flags&FRESH!=0 && i.flags&PAUSED==0 && i.frame_us!=0 && i.target_us==33_333 && i.mem_mib!=0;
            // Read only our own cumulative process counter. No external ADB,
            // /proc/<other pid>, root, or direct memory mutation.
            let faults=if active { fs::read_to_string("/proc/self/stat").ok().and_then(|s|parse_major_faults(&s)) } else {None};
            let advice=self.guard.update(Sample {elapsed_ms:ms,major_faults:faults.unwrap_or(0),
                available_mib:i.mem_mib,active:active && faults.is_some()});
            let base=o.prefetch;
            combine(o,advice);
            if self.last!=advice || self.samples%30==1 {
                log(&format!("mem={}MiB major_total={} advice={advice:?} prefetch_base={base} prefetch_recomendado={} telemetria={}",
                    i.mem_mib,faults.map(|v|v.to_string()).unwrap_or_else(||"?".into()),o.prefetch,
                    if active && faults.is_some() {"valida"} else {"indisponivel_ou_pausada"}));
            }
            self.last=advice;
        }
    }
    static RT:OnceLock<Mutex<Runtime>>=OnceLock::new();
    pub(crate) fn adjust(i:&Input,o:&mut Output) {
        if let Ok(mut rt)=RT.get_or_init(||Mutex::new(Runtime::new())).try_lock(){rt.adjust(i,o);}
    }
}
#[cfg(target_os="android")]
pub(crate) use android::adjust;
#[cfg(not(target_os="android"))]
pub(crate) fn adjust(_: &Input, _: &mut Output) {}

#[cfg(test)]
mod tests {
    use super::*;
    fn out(prefetch:u32)->Output { Output{prune_ms:4,prefetch,memory:1,late:1} }
    #[test]
    fn preserves_existing_output_except_speculation() {
        let mut o=out(1);
        combine(&mut o,Advice::Unchanged);
        assert_eq!(o,out(1));
        combine(&mut o,Advice::DeferSpeculative);
        assert_eq!(o,out(0));
    }
    #[test]
    fn never_reenables_restriction_from_existing_policy() {
        let mut o=out(0);
        combine(&mut o,Advice::Unchanged);
        assert_eq!(o,out(0));
        combine(&mut o,Advice::DeferSpeculative);
        assert_eq!(o,out(0));
    }
}
