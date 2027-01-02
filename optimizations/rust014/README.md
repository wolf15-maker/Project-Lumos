# Política Rust014 — fonte recuperada

Código original da camada de política de desempenho, com crate `lumos007_policy`, recuperado do kit Rust014. O APK candidato Project Lumos 1.1.1 contém o marcador `[lumos014]` nesse componente. A correspondência bit a bit do binário requer recompilação e ainda não foi demonstrada.

## Compilar e testar no Termux ARM64

```bash
cargo test --locked --offline
RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,-z,common-page-size=16384 -C link-arg=-Wl,-soname,liblumos007_policy.so" cargo build --release --locked --offline
```

O módulo não contém jogos, driver, APK, chaves ou saves. Não substitui o conjunto completo de fontes do Project Lumos. Esta publicação de código-fonte parcial não é uma release do APK.
