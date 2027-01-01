// Offline replay of the observer's CSV rows. Writes no device settings.
#[path = "bounded013.rs"]
mod bounded013;
use bounded013::{BoundedGuard, pressure013::{Advice, Sample}};
use std::{env, fs, process::ExitCode};
fn run() -> Result<(), String> {
    let path = env::args().nth(1).ok_or("uso: replay013 caminho-do-relatorio")?;
    let report = fs::read_to_string(path).map_err(|e| e.to_string())?;
    let mut guard = BoundedGuard::default();
    let mut old = 0u32;
    let mut new = 0u32;
    let mut total = 0u32;
    let mut last: Option<(u64, bool, bool)> = None;
    let (mut old_ms, mut new_ms) = (0u64, 0u64);
    for line in report.lines() {
        if !line.as_bytes().first().is_some_and(|b| b.is_ascii_digit()) { continue; }
        let fields: Vec<_> = line.split(',').collect();
        if fields.len() != 5 { return Err("linha de amostra invalida".into()); }
        let t: u64 = fields[0].parse().map_err(|_| "timestamp invalido")?;
        let mem: u32 = fields[1].parse().map_err(|_| "memoria invalida")?;
        let fault: u64 = fields[2].parse().map_err(|_| "contador invalido")?;
        let a = match fields[4].trim() {
            "DeferSpeculative" => true, "Unchanged" => false,
            _ => return Err("recomendacao desconhecida".into()),
        };
        let b = guard.update(Sample { elapsed_ms: t, major_faults: fault, available_mib: mem, active: true })
            == Advice::DeferSpeculative;
        if let Some((prev, aa, bb)) = last {
            let dt = t.checked_sub(prev).ok_or("tempo fora de ordem")?;
            if (500..=2500).contains(&dt) {
                if aa { old_ms += dt; }
                if bb { new_ms += dt; }
            }
        }
        last = Some((t, a, b));
        total += 1;
        if a { old += 1; }
        if b { new += 1; }
    }
    if total < 2 { return Err("amostras insuficientes".into()); }
    println!("RUST013_REPLAY_APENAS");
    println!("AMOSTRAS={total}");
    println!("ORIGINAL_DEFERIR={old}");
    println!("LIMITADO_DEFERIR={new}");
    println!("ORIGINAL_SEGUNDOS_OBSERVADOS={:.3}", old_ms as f64 / 1000.0);
    println!("LIMITADO_SEGUNDOS_OBSERVADOS={:.3}", new_ms as f64 / 1000.0);
    println!("CONFIGURACAO_APLICADA=NAO");
    println!("RUST013_REPLAY_PASS");
    Ok(())
}
fn main() -> ExitCode {
    match run() {
        Ok(()) => ExitCode::SUCCESS,
        Err(e) => { eprintln!("RUST013_REPLAY_FAILED: {e}"); ExitCode::FAILURE }
    }
}
