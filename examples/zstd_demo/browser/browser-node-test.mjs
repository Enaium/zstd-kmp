// Headless verification of the Kotlin/Wasm -> JS glue -> Emscripten zstd
// pipeline. Stubs the DOM node the demo writes to, initializes the glue, then
// imports the Kotlin executable.
globalThis.HTMLElement = class {};
const output = Object.assign(new globalThis.HTMLElement(), { textContent: '' });
globalThis.document = {
    getElementById: (id) => (id === 'output' ? output : null),
};

const { initZstdKmp } = await import('./node_modules/@enaium/zstd-kmp/zstd_kmp_glue.js');
await initZstdKmp();
await import('./kotlin/zstd-kmp-examples-zstd_demo-browser.mjs');

console.log(output.textContent);
if (!output.textContent.includes('ALL DEMOS PASSED')) {
    console.error('zstd demo failed');
    process.exit(1);
}
