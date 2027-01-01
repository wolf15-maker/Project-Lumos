//! CPU experiment for an application's own Vulkan replay worker. No change to
//! game assets, frame pacing, GPU configuration, or the original 007 policy.
//! The policy uses one-second host samples, not individual frame latencies.
#[derive(Clone, Copy, Debug)]
struct Sample { frame: u32, gpu: u32, mem: u32, thermal: i32 }
impl Sample {
    fn valid(self) -> bool {
        (20_000..=75_000).contains(&self.frame)
            && (500..=30_000).contains(&self.gpu)
            && self.gpu.saturating_mul(100) <= self.frame.saturating_mul(80)
            && self.mem >= 1024 && (0..=1).contains(&self.thermal)
    }
    fn late(self) -> bool { self.valid() && self.frame >= 37_500 && self.gpu <= 26_000 }
}
#[derive(Clone, Copy, Debug, Default)]
struct Window { n: u32, frame: u64, gpu: u64, mem: u64 }
impl Window {
    fn add(&mut self, s: Sample) {
        self.n += 1; self.frame += s.frame as u64;
        self.gpu += s.gpu as u64; self.mem += s.mem as u64;
    }
    fn avg(self) -> (u64,u64,u64) {
        let n = self.n.max(1) as u64;
        (self.frame/n,self.gpu/n,self.mem/n)
    }
}
fn comparable(a: u64, b: u64, pct: u64, floor: u64) -> bool {
    a.abs_diff(b) <= (a.max(b)*pct/100).max(floor)
}
fn win(a: Window, b: Window, c: Window) -> bool {
    if a.n != 10 || b.n != 10 || c.n != 10 { return false; }
    let (af,ag,am)=a.avg(); let (bf,bg,bm)=b.avg(); let (cf,cg,cm)=c.avg();
    comparable(af,cf,15,2_000) &&
    comparable(ag,bg,15,2_500) && comparable(cg,bg,15,2_500) &&
    comparable(am,bm,0,256) && comparable(cm,bm,0,256) &&
    [af,cf].into_iter().all(|f| f.saturating_sub(bf) >= 2_000 && bf*100 <= f*92)
}
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum Phase { Idle, Base, Probe, Verify, Hold, Cooldown }
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum Action { None, Probe, RestoreProbe, Hold, RestoreSafety, RestoreExpired, Abort }
struct Policy {
    phase: Phase, late: u32, count: u32, attempts: u32,
    a: Window, b: Window, c: Window,
}
impl Policy {
    const fn new() -> Self {
        Self{ phase:Phase::Idle,late:0,count:0,attempts:0,
          a:Window{n:0,frame:0,gpu:0,mem:0},
          b:Window{n:0,frame:0,gpu:0,mem:0},
          c:Window{n:0,frame:0,gpu:0,mem:0} }
    }
    fn cool(&mut self) { self.phase=Phase::Cooldown; self.count=120; self.late=0; }
    fn active(&self) -> bool { matches!(self.phase,Phase::Probe|Phase::Hold) }
    fn needs_sample(&self) -> bool {
        matches!(self.phase,Phase::Base|Phase::Probe|Phase::Verify|Phase::Hold)
    }
    fn failed(&mut self) { self.cool(); }
    fn step(&mut self, s: Option<Sample>) -> Action {
        if self.phase == Phase::Cooldown {
            self.count=self.count.saturating_sub(1);
            if self.count==0 { self.phase=Phase::Idle; }
            return Action::None;
        }
        let Some(s)=s.filter(|s|s.valid()) else {
            let active=self.active();
            let busy=self.needs_sample();
            if busy { self.cool(); } else {self.late=0;}
            return if active {Action::RestoreSafety} else if busy {Action::Abort} else {Action::None};
        };
        match self.phase {
            Phase::Idle => {
                if self.attempts>=3 {return Action::None;}
                self.late=if s.late() {self.late+1} else {0};
                if self.late>=5 {
                    self.phase=Phase::Base; self.a=Window::default();
                    self.b=Window::default(); self.c=Window::default();self.count=0;
                }
            }
            Phase::Base => {
                if !s.late() {self.cool();return Action::Abort;}
                self.a.add(s);
                if self.a.n==10 {
                    self.phase=Phase::Probe;self.count=3;self.attempts+=1;
                    return Action::Probe;
                }
            }
            Phase::Probe => {
                if self.count>0 {self.count-=1;} else {self.b.add(s);}
                if self.b.n==10 {
                    self.phase=Phase::Verify;self.count=3;
                    return Action::RestoreProbe;
                }
            }
            Phase::Verify => {
                if self.count>0 {self.count-=1;} else {self.c.add(s);}
                if self.c.n==10 {
                    if win(self.a,self.b,self.c) {
                        self.phase=Phase::Hold;self.count=40;
                        return Action::Hold;
                    }
                    self.cool();return Action::Abort;
                }
            }
            Phase::Hold => {
                self.count=self.count.saturating_sub(1);
                if self.count==0 {self.cool();return Action::RestoreExpired;}
            }
            Phase::Cooldown => {}
        }
        Action::None
    }
}

#[cfg(target_os="android")]
mod android {
    use super::*;
    use crate::{Input, FRESH, PAUSED};
    use std::{ffi::{c_char,c_int,c_void,CString},fs,mem,sync::{Mutex,OnceLock},time::{Duration,Instant}};
    const RTLD_NOW:c_int=2;
    const RTLD_NOLOAD:c_int=4;
    #[link(name="dl")]
    extern "C" {
        fn dlopen(name:*const c_char,flags:c_int)->*mut c_void;
        fn dlsym(handle:*mut c_void,name:*const c_char)->*mut c_void;
    }
    #[link(name="log")]
    extern "C" { fn __android_log_write(prio:c_int,tag:*const c_char,text:*const c_char)->c_int; }
    extern "C" {
        fn sched_getaffinity(pid:c_int,size:usize,mask:*mut c_void)->c_int;
        fn sched_setaffinity(pid:c_int,size:usize,mask:*const c_void)->c_int;
    }
    fn log(s:&str) {
        if let Ok(c)=CString::new(format!("[lumos008] {s}")) {
            unsafe {__android_log_write(4,b"nxnative\0".as_ptr().cast(),c.as_ptr());}
        }
    }
    fn manual() -> bool {
        ["DM_VK_AFF_REPLAY","DM_VK_AFF_ALL"].iter().any(|k|std::env::var_os(k).map(|v|!v.is_empty()).unwrap_or(false))
    }
    type Fps=unsafe extern "C" fn(*mut f32,c_int)->c_int;
    type ThermalGet=unsafe extern "C" fn(*mut c_void)->c_int;
    type ThermalAcquire=unsafe extern "C" fn()->*mut c_void;
    struct Api {fps:Fps,thermal_get:ThermalGet,thermal:usize}
    impl Api {
        fn open()->Option<Self> {
            unsafe {
                // Only resolve the already-loaded host; never load another game host.
                let h=dlopen(b"libnxhost.so\0".as_ptr().cast(),RTLD_NOW|RTLD_NOLOAD);
                let a=dlopen(b"libandroid.so\0".as_ptr().cast(),RTLD_NOW);
                if h.is_null()||a.is_null(){return None;}
                let f=dlsym(h,b"nxhost_fps\0".as_ptr().cast());
                let p=dlsym(a,b"AThermal_acquireManager\0".as_ptr().cast());
                let g=dlsym(a,b"AThermal_getCurrentThermalStatus\0".as_ptr().cast());
                if f.is_null()||p.is_null()||g.is_null(){return None;}
                let acquire:ThermalAcquire=mem::transmute(p);
                let t=acquire();
                if t.is_null(){return None;}
                Some(Self{fps:mem::transmute(f),thermal_get:mem::transmute(g),thermal:t as usize})
            }
        }
        fn sample(&self,i:&Input)->Option<Sample>{
            if i.flags&FRESH==0 || i.flags&PAUSED!=0 || i.target_us!=33_333 || i.mem_mib<1024 {return None;}
            let thermal=unsafe{(self.thermal_get)(self.thermal as *mut c_void)};
            if !(0..=1).contains(&thermal){return None;}
            let mut v=[0f32;6];
            let ok=unsafe{(self.fps)(v.as_mut_ptr(),6)};
            if ok==0 || !v[2].is_finite() || !v[5].is_finite() ||
               !(20.0..=75.0).contains(&v[2]) || !(0.5..=30.0).contains(&v[5]) ||
               (v[2]*1000.0) < i.frame_us as f32*0.85 ||
               (v[2]*1000.0) > i.frame_us as f32*1.15 {return None;}
            Some(Sample{frame:(v[2]*1000.0) as u32,gpu:(v[5]*1000.0) as u32,mem:i.mem_mib,thermal})
        }
    }
    #[derive(Clone,Copy,Debug,PartialEq,Eq)]
    struct Mask([u64;16]);
    fn mask(tid:i32)->Option<Mask>{
        let mut m=Mask([0;16]);
        let r=unsafe{sched_getaffinity(tid,mem::size_of::<Mask>(),m.0.as_mut_ptr().cast())};
        if r==0 && m.0.iter().any(|&x|x!=0){Some(m)}else{None}
    }
    fn set(tid:i32,m:Mask)->bool{
        unsafe{sched_setaffinity(tid,mem::size_of::<Mask>(),m.0.as_ptr().cast())==0}
    }
    fn identity(tid:i32)->Option<u64>{
        let base=format!("/proc/self/task/{tid}");
        if fs::read_to_string(format!("{base}/comm")).ok()?.trim()!="vk-replay"{return None;}
        let stat=fs::read_to_string(format!("{base}/stat")).ok()?;
        stat.rsplit_once(')')?.1.split_whitespace().nth(19)?.parse().ok()
    }
    fn find_worker()->Option<(i32,u64)>{
        let mut found=None;
        for item in fs::read_dir("/proc/self/task").ok()?.flatten(){
            let Some(tid)=item.file_name().to_str().and_then(|s|s.parse::<i32>().ok()) else{continue;};
            if let Some(id)=identity(tid){
                if found.is_some(){return None;} found=Some((tid,id));
            }
        }
        found
    }
    fn capacities(original:Mask)->Option<Mask>{
        if original.0[1..].iter().any(|&x|x!=0){return None;}
        let ids:Vec<u32>=(0..64).filter(|&i|original.0[0] & (1u64<<i)!=0).collect();
        let read = |suffix:&str| -> Option<Vec<(u32,u64)>>{
            ids.iter().map(|&i|{
                let n=fs::read_to_string(format!("/sys/devices/system/cpu/cpu{i}/{suffix}")).ok()?.trim().parse::<u64>().ok()?;
                if (1..=20_000_000).contains(&n){Some((i,n))}else{None}
            }).collect()
        };
        let mut v=read("cpu_capacity").or_else(||read("cpufreq/cpuinfo_max_freq"))?;
        if v.len()<3{return None;} v.sort_by_key(|p|p.1);
        let max=v.last()?.1;
        let mut best=(0u64,0usize);
        // Require two or more faster CPUs, not just a single prime core.
        for i in 1..v.len()-1 {
            let gap=v[i].1-v[i-1].1;
            if gap>best.0{best=(gap,i);}
        }
        if best.0*100<max*15{return None;}
        let mut m=Mask([0;16]);
        for &(i,_) in &v[best.1..]{m.0[0]|=1u64<<i;}
        if m.0[0].count_ones()>=2 && m!=original{Some(m)}else{None}
    }
    #[derive(Clone,Copy)]
    struct Lease {tid:i32,id:u64,original:Mask,trial:Mask}
    impl Lease {
        fn find()->Option<Self>{
            let (tid,id)=find_worker()?;
            let original=mask(tid)?;
            let trial=capacities(original)?;
            Some(Self{tid,id,original,trial})
        }
        fn same(&self)->bool{identity(self.tid)==Some(self.id)}
        fn apply(&self)->bool{
            self.same() && mask(self.tid)==Some(self.original) && set(self.tid,self.trial)
        }
        fn restore(&self)->bool{
            if !self.same(){return true;}
            match mask(self.tid){
                Some(m) if m==self.trial=>{
                    set(self.tid,self.original)
                }
                Some(_)=>true, // do not override another controller's new mask
                None=>false
            }
        }
        fn in_effect(&self)->bool{self.same() && mask(self.tid)==Some(self.trial)}
    }
    struct Runtime {policy:Policy,api:Option<Api>,init:bool,disabled:bool,
        lease:Option<Lease>,applied:bool,last:Option<Instant>,ticks:u32}
    impl Runtime {
        const fn new()->Self{Self{policy:Policy::new(),api:None,init:false,disabled:false,
            lease:None,applied:false,last:None,ticks:0}}
        fn restore(&mut self)->bool{
            if !self.applied{return true;}
            if let Some(l)=self.lease {
                if l.restore(){self.applied=false;log("afinidade inicial restaurada (ou alterada pelo host)");return true;}
                log("restauracao pendente; repetindo sem novos ajustes");return false;
            }
            self.applied=false;true
        }
        fn apply(&mut self,hold:bool)->bool {
            if !hold {self.lease=Lease::find();}
            let Some(l)=self.lease else{log("sem mascara heterogenea segura / worker unico; nenhum ajuste");return false;};
            if manual()||!l.apply(){log("afinidade indisponivel ou controlada manualmente");return false;}
            // Once set, keep the lease even if readback fails: restore conservatively.
            self.applied=true;
            if !l.in_effect(){
                // A cpuset may intersect the requested mask. If readback is a
                // subset immediately after our syscall, record the actual mask
                // so it can be restored without clobbering other changes.
                if let Some(m)=mask(l.tid).filter(|m|l.same() && m.0[1..].iter().all(|&x|x==0) && m.0[0] & !l.trial.0[0]==0){
                    self.lease=Some(Lease{trial:m,..l});
                }
                log("mascara de teste nao aplicada integralmente");self.restore();return false;
            }
            log(&format!("{} tid={} mascara=0x{:x}->0x{:x}",if hold{"ganho A-B-A; janela de 40s"}else{"teste CPU B"},l.tid,l.original.0[0],l.trial.0[0]));
            true
        }
        fn tick(&mut self,i:&Input){
            self.ticks=self.ticks.wrapping_add(1);
            if !self.init {
                self.init=true;
                if std::env::var("LUMOS008").ok().as_deref()==Some("0")||manual(){
                    self.disabled=true;log("CPU desativada por configuracao manual; Rust007 mantido");
                } else {
                    self.api=Api::open();
                    self.disabled=self.api.is_none();
                    log(if self.disabled{"API de GPU/temperatura indisponivel; Rust007 mantido"}else{"CPU adaptativa pronta; avaliacao conservadora A-B-A"});
                }
            }
            if self.disabled {self.restore();return;}
            let now=Instant::now();
            let continuous=self.last.map(|t|now.duration_since(t)<=Duration::from_millis(2500)).unwrap_or(true);
            self.last=Some(now);
            if self.applied && (!self.lease.map(|l|l.in_effect()).unwrap_or(false)||!continuous||manual()){
                self.restore();self.policy.failed();
                return;
            }
            if self.applied&&!self.policy.active(){if !self.restore(){return;}}
            // Avoid GPU-query overhead while healthy or in cooldown. An active
            // measurement always checks pause, memory and Android thermal status.
            let wants=self.policy.needs_sample() || (self.policy.phase==Phase::Idle && i.frame_us>=37_500);
            let s=if wants&&continuous&&!manual(){self.api.as_ref().and_then(|a|a.sample(i))}else{None};
            let action=self.policy.step(s);
            match action {
                Action::Probe=>{if !self.apply(false){self.policy.failed();}},
                Action::RestoreProbe=>{if !self.restore(){self.policy.failed();}},
                Action::Hold=>{
                    let (a,_,_)=self.policy.a.avg();let (b,_,_)=self.policy.b.avg();let (c,_,_)=self.policy.c.avg();
                    log(&format!("A/B/A2: {:.1}/{:.1}/{:.1}ms (medias 1s, cenas comparaveis por proxy)",a as f64/1000.0,b as f64/1000.0,c as f64/1000.0));
                    if !self.apply(true){self.policy.failed();}
                }
                Action::RestoreSafety|Action::RestoreExpired=>{self.restore();},
                Action::Abort=>{self.restore();log("teste sem evidencia comparavel; ajuste original mantido");},
                Action::None=>{}
            }
            if self.ticks%30==0 {
                log(&format!("fase={:?} aplicado={} tentativas={} mem={}MiB quadro={}us",self.policy.phase,self.applied,self.policy.attempts,i.mem_mib,i.frame_us));
            }
        }
    }
    // The 007 launcher invokes this on its policy worker once a second.
    // If another call overlaps, leave the active policy undisturbed.
    static RT:OnceLock<Mutex<Runtime>>=OnceLock::new();
    pub(crate) fn tick(i:&Input){
        if let Ok(mut r)=RT.get_or_init(||Mutex::new(Runtime::new())).try_lock(){r.tick(i);}
    }
}
#[cfg(target_os="android")]
pub(crate) use android::tick;
#[cfg(not(target_os="android"))]
pub(crate) fn tick(_: &crate::Input) {}

#[cfg(test)]
mod tests {
    use super::*;
    fn s(f:u32)->Sample{Sample{frame:f,gpu:20_000,mem:1800,thermal:0}}
    fn enter(p:&mut Policy){
        for _ in 0..5 {assert_eq!(p.step(Some(s(45_000))),Action::None);}
        for _ in 0..9 {assert_eq!(p.step(Some(s(45_000))),Action::None);}
        assert_eq!(p.step(Some(s(45_000))),Action::Probe);
    }
    fn after_probe(p:&mut Policy,f:u32){
        for _ in 0..12{assert_eq!(p.step(Some(s(f))),Action::None);}
        assert_eq!(p.step(Some(s(f))),Action::RestoreProbe);
    }
    #[test] fn wins_only_after_reverse_baseline(){
        let mut p=Policy::new();enter(&mut p);after_probe(&mut p,34_000);
        for _ in 0..12{assert_eq!(p.step(Some(s(45_000))),Action::None);}
        assert_eq!(p.step(Some(s(45_000))),Action::Hold);
        for _ in 0..39{assert_eq!(p.step(Some(s(34_000))),Action::None);}
        assert_eq!(p.step(Some(s(34_000))),Action::RestoreExpired);
    }
    #[test] fn scene_changed_does_not_win(){
        let mut p=Policy::new();enter(&mut p);after_probe(&mut p,34_000);
        for _ in 0..12 {assert_eq!(p.step(Some(s(34_000))),Action::None);}
        assert_eq!(p.step(Some(s(34_000))),Action::Abort);
    }
    #[test] fn no_gain_rejected(){
        let mut p=Policy::new();enter(&mut p);after_probe(&mut p,44_000);
        for _ in 0..12 {p.step(Some(s(45_000)));}
        assert_eq!(p.step(Some(s(45_000))),Action::Abort);
    }
    #[test] fn thermal_and_pause_restore(){
        let mut p=Policy::new();enter(&mut p);
        assert_eq!(p.step(Some(Sample{thermal:2,..s(44_000)})),Action::RestoreSafety);
        let mut p=Policy::new();enter(&mut p);
        assert_eq!(p.step(None),Action::RestoreSafety);
    }
    #[test] fn no_trial_when_healthy_gpu_bound_or_memory_low(){
        let mut p=Policy::new();
        for _ in 0..100 {
            for sample in [s(33_000),Sample{gpu:35_000,..s(45_000)},Sample{mem:700,..s(45_000)}] {
                assert_eq!(p.step(Some(sample)),Action::None);
            }
        }
        assert_eq!(p.phase,Phase::Idle);
    }
}
