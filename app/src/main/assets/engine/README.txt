STOCKFISH WASM — DROP FILES HERE
=================================

ChessShovel uses Stockfish 19 WASM (same build as the browser extension).

Steps to wire it in:
1. Copy from the ChessShovel-v5-cx browser extension:
     engine/stockfish-19-lite-single.js
     engine/stockfish-19-lite-single.wasm

   Into this directory:
     app/src/main/assets/engine/

2. The stockfish.html bridge script will auto-detect and load them.
   No other code changes needed.

Stockfish is licensed under GPL v3.
Maia weights (ONNX) are from CSSLab, licensed under AGPLv3.
See assets/repulsor/MODEL-LICENSE.txt for Maia attribution.

For the production release, consider compiling Stockfish as a native .so via JNI
(arm64-v8a + armeabi-v7a) for ~3-5x speed improvement over WASM on Android.
The EngineBridge class has a JNI slot ready — swap the WebView path for a
native bridge when the .so build is ready.
