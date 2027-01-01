// Project Lumos: startup defaults for the 012-8 profile, not a new rendering engine.
// No setting is written to disk. Existing per-user environment values take priority.
const DEFAULTS: [(&str, &str); 7] = [
    ("DM_VK_ENC_SPIN", "100"),
    ("DM_VK_ENC_BATCH", "4096"),
    ("DM_VK_PUSH_DELTA", "1"),
    ("DM_VK_PRUNE_MS", "4"),
    ("DM_VK_IMG_RESERVE_MB", "1792"),
    ("DM_VK_PCACHE_SAVE_S", "600"),
    ("DM_VK_PCACHE_SAVE_SLOW_S", "600"),
];

fn for_each_default(mut apply: impl FnMut(&str, &str)) {
    for (key, value) in DEFAULTS {
        apply(key, value);
    }
}

#[cfg(target_os = "android")]
pub fn install() {
    use std::ffi::{c_char, c_int, CString};
    use std::sync::Once;

    extern "C" {
        fn getenv(name: *const c_char) -> *const c_char;
        fn setenv(name: *const c_char, value: *const c_char, overwrite: c_int) -> c_int;
    }
    #[link(name = "log")]
    extern "C" {
        fn __android_log_write(prio: c_int, tag: *const c_char, text: *const c_char) -> c_int;
    }
    static INSTALL: Once = Once::new();
    // Called by ABI handshake: after the launcher's env import, before host threads.
    // The launcher already sets environment entries during this same startup phase.
    INSTALL.call_once(|| {
        for_each_default(|key, value| {
            let Ok(k) = CString::new(key) else { return };
            let Ok(v) = CString::new(value) else { return };
            let status = unsafe {
                if !getenv(k.as_ptr()).is_null() {
                    "override_preservado"
                } else if setenv(k.as_ptr(), v.as_ptr(), 0) == 0 {
                    "default_instalado"
                } else {
                    "falha_setenv"
                }
            };
            if let Ok(line) = CString::new(format!("[lumos012-profile] {key}={value} {status}")) {
                unsafe {
                    __android_log_write(4, b"nxnative\0".as_ptr().cast(), line.as_ptr());
                }
            }
        });
    });
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::collections::BTreeMap;
    #[test]
    fn exact_defaults_and_no_experimental_values() {
        let mut env = BTreeMap::new();
        for_each_default(|k, v| { env.entry(k.to_owned()).or_insert(v.to_owned()); });
        assert_eq!(env.len(), 7);
        assert_eq!(env["DM_VK_ENC_SPIN"], "100");
        assert_eq!(env["DM_VK_IMG_RESERVE_MB"], "1792");
        assert_eq!(env["DM_VK_ENC_BATCH"], "4096");
        assert_eq!(env["DM_VK_PRUNE_MS"], "4");
        assert!(!env.contains_key("DM_VK_PCACHE_SAVE_BIG_S"));
    }
    #[test]
    fn existing_overrides_win() {
        let mut env = BTreeMap::from([("DM_VK_ENC_SPIN".to_owned(), "175".to_owned())]);
        for_each_default(|k, v| { env.entry(k.to_owned()).or_insert(v.to_owned()); });
        assert_eq!(env["DM_VK_ENC_SPIN"], "175");
        assert_eq!(env["DM_VK_PUSH_DELTA"], "1");
    }
}
