// Headless verification of the Kotlin/JS -> JS glue -> Emscripten zstd
// pipeline. The glue must be initialized before the Kotlin bundle runs.
import { initZstdKmp } from './node_modules/@enaium/zstd-kmp/zstd_kmp_glue.js';

await initZstdKmp();
await import('./kotlin/zstd-kmp-examples-zstd_demo-js.js');
