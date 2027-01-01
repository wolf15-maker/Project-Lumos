// Read-only sampling of a process via Android Debug Bridge.
// Never writes files or environment settings on the device.
#[path = "pressure013.rs"]
mod pressure013;
use pressure013::{parse_major_faults, Advice, Guard, Sample};
use std::{env, process::{Command, ExitCode}, thread, time::{Duration, Instant}};

#[derive(Debug)]
struct Counters { major: u64, start: u64, mem: u32 }

fn parse(text: &str) -> Option<Counters> {
    let mut lines = text.lines();
    let stat = lines.next()?;
    let major = parse_major_faults(stat)?;
    let start = stat.rsplit_once(')')?.1.split_whitespace().nth(19)?.parse().ok()?;
    let mem = lines.find_map(|s| s.strip_prefix("MemAvailable:"))?
        .split_whitespace().next()?.parse::<u64>().ok()? / 1024;
    let mem = u32::try_from(mem).ok()?;
    if mem == 0 || start == 0 { return None; }
    Some(Counters { major, start, mem })
}

fn read(pid: u32) -> Result<Counters, String> {
    // Numeric PID only; do not read other processes or private app files.
    let script = format!("cat /proc/{pid}/stat && grep '^MemAvailable:' /proc/meminfo");
    let out = Command::new("adb").args(["shell", &script]).output()
        .map_err(|e| format!("ADB_INDISPONIVEL: {e}"))?;
    if !out.status.success() { return Err("LEITURA_NEGADA_OU_PROCESSO_ENCERRADO".into()); }
    let text = String::from_utf8_lossy(&out.stdout);
    parse(&text).ok_or_else(|| "TELEMETRIA_INDISPONIVEL".into())
}

fn run() -> Result<(), String> {
    let mut args = env::args().skip(1);
    let pid: u32 = args.next().ok_or("uso: observer013 PID [duracao_segundos]")?
        .parse().map_err(|_| "PID_INVALIDO")?;
    if pid == 0 { return Err("PID_INVALIDO".into()); }
    let seconds: u64 = args.next().map(|s| s.parse()).transpose()
        .map_err(|_| "DURACAO_INVALIDA")?.unwrap_or(180);
    if !(15..=600).contains(&seconds) || args.next().is_some() { return Err("DURACAO_INVALIDA_15_A_600".into()); }

    let mut guard = Guard::default();
    let start = Instant::now();
    let first = read(pid)?;
    let identity = first.start;
    let mut samples: u32 = 0;
    let mut deferred: u32 = 0;
    let mut transitions: u32 = 0;
    let mut gaps: u32 = 0;
    let mut last = None;
    let mut first_counter = Some(first);
    let mut total_rate_max = 0u64;
    let mut previous_advice = Advice::Unchanged;
    let mut min_mem = u32::MAX;
    println!("RUST013_OBSERVACAO_APENAS");
    println!("DURACAO_ALVO_S={seconds}");
    println!("elapsed_ms,mem_available_mib,major_faults_total,major_faults_s,advice");
    while start.elapsed() < Duration::from_secs(seconds) {
        let counters = match first_counter.take() {
            Some(c) => c,
            None => read(pid)?,
        };
        if counters.start != identity { return Err("PID_REUTILIZADO; OBSERVACAO_INTERROMPIDA".into()); }
        let t = start.elapsed().as_millis().min(u128::from(u64::MAX)) as u64;
        let rate = match last {
            Some((old_t, old_major)) => {
                let dt = t.checked_sub(old_t).unwrap_or(0);
                if !(500..=2500).contains(&dt) || counters.major < old_major {
                    gaps += 1;
                    None
                } else {
                    Some(((u128::from(counters.major - old_major) * 1000) / u128::from(dt)).min(u128::from(u64::MAX)) as u64)
                }
            }
            None => None,
        };
        let advice = guard.update(Sample {
            elapsed_ms: t, major_faults: counters.major, available_mib: counters.mem, active: true,
        });
        if advice != previous_advice { transitions += 1; }
        previous_advice = advice;
        if advice == Advice::DeferSpeculative { deferred += 1; }
        if let Some(r) = rate { total_rate_max = total_rate_max.max(r); }
        samples += 1;
        min_mem = min_mem.min(counters.mem);
        println!("{t},{},{},{},{:?}", counters.mem, counters.major,
                 rate.map(|r| r.to_string()).unwrap_or_else(|| "-".into()), advice);
        last = Some((t, counters.major));
        // ADB overhead is included in the real interval, not assumed to be 1s.
        thread::sleep(Duration::from_secs(1));
    }
    println!("AMOSTRAS={samples}");
    println!("AMOSTRAS_DEFERIR={deferred}");
    println!("TRANSICOES={transitions}");
    println!("INTERVALOS_INVALIDOS={gaps}");
    println!("MEM_AVAILABLE_MIN_MIB={min_mem}");
    println!("MAJOR_FAULTS_PICO_S={total_rate_max}");
    println!("CONFIGURACAO_APLICADA=NAO");
    if u64::from(samples) < seconds / 2 { return Err("COBERTURA_INSUFICIENTE".into()); }
    if gaps > samples / 10 { return Err("INTERVALOS_INSTAVEIS".into()); }
    println!("RUST013_OBSERVACAO_PASS");
    Ok(())
}

fn main() -> ExitCode {
    match run() {
        Ok(()) => ExitCode::SUCCESS,
        Err(e) => { eprintln!("RUST013_OBSERVACAO_INCOMPLETA: {e}"); ExitCode::FAILURE }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn reads_process_local_counter_and_identity() {
        // fields: state (3), ppid..flags (4..9), minflt..cmajflt
        // (10..13), utime..itrealvalue (14..21), starttime (22).
        let s = "123 (app ) worker) S 0 0 0 0 0 0 5 0 456 0 0 0 0 0 0 0 0 0 789 0\nMemAvailable: 1536000 kB\n";
        let c = parse(s).unwrap();
        assert_eq!((c.major, c.start, c.mem), (456, 789, 1500));
    }
    #[test]
    fn rejects_unknown_memory_and_denied_stat() {
        assert!(parse("Permission denied\nMemAvailable: 1540000 kB").is_none());
        assert!(parse("123 (app) S 0 0\nMemAvailable: 0 kB").is_none());
    }
}
