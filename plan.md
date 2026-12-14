# Rust migration plan: botfish2 (Kotlin)

1 package, 74 source files (11900 lines), 18 test files, 0 UI files, grouped into 10 units.

| Ready | Caution | Blocked | Keep in source language |
| ---: | ---: | ---: | ---: |
| 0 | 0 | 10 | 0 |

## Start here

No unit is a safe first port yet. See the blocked units and dependencies below.

## Order by package

Packages come after the workspace packages they use. Inside a package, port by wave: a unit's imports are in earlier waves.

### 1. app (`app`, portable, 18 test files)

| Wave | Unit | Status | Lines | Readiness | Bridge | Main risks |
| ---: | --- | --- | ---: | ---: | --- | --- |
| 0 | `app/src/release/java/com/fishbot/control/` | blocked | 6 | 90 | JNI | Null references (1) |
| 0 | `app/src/main/java/com/fishbot/` | blocked | 25 | 68 | JNI | Class inheritance (1); Callback-shaped APIs (1) |
| 0 | `app/src/debug/java/com/fishbot/control/` | blocked | 90 | 26 | JNI | Callback-shaped APIs (2); Integer width and overflow (2) |
| 0 | `app/src/main/java/com/fishbot/control/` | blocked | 2031 | 0 | JNI | String offsets and slicing (2); Integer width and overflow (200) |
| 0 | `app/src/main/java/com/fishbot/input/` | blocked | 583 | 0 | JNI | Concurrency (15); Null references (12) |
| 1 | `app/src/release/java/com/fishbot/capture/` | blocked | 8 | 80 | JNI | - |
| 1 | `app/src/debug/java/com/fishbot/capture/` | blocked | 26 | 59 | JNI | Integer width and overflow (11); Clock and random numbers (1) |
| 1 | `app/src/main/java/com/fishbot/capture/` | blocked | 8265 | 0 | JNI | String offsets and slicing (4); Integer width and overflow (166) |
| 2 | `app/src/debug/java/com/fishbot/overlay/` | blocked | 630 | 0 | JNI | Integer width and overflow (65); Null references (17) |
| 2 | `app/src/debug/java/com/fishbot/ui/` | blocked | 236 | 0 | JNI | Integer width and overflow (14); Division and modulo (9) |

## Maven dependencies

| Package | Units | Rust | Fit | Note |
| --- | ---: | --- | --- | --- |
| `android.content` | 9 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.util` | 7 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.graphics` | 6 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.os` | 6 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.view` | 4 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.app` | 3 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `androidx.datastore` | 3 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.annotation` | 2 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.hardware` | 2 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.net` | 2 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.provider` | 2 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.widget` | 2 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `androidx.core` | 2 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.animation` | 1 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `android.media` | 1 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `androidx.activity` | 1 | - | none | UI and lifecycle: an application rewrite, not a port. |
| `androidx.annotation` | 1 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `androidx.compose` | 1 | - | none | UI and lifecycle: an application rewrite, not a port. |
| `androidx.lifecycle` | 1 | - | none | UI and lifecycle: an application rewrite, not a port. |
| `androidx.navigation` | 1 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `androidx.savedstate` | 1 | - | none | The Android framework is the platform the port runs under, not a library it replaces. |
| `org.lsposed` | 2 | ? | unknown |  |
| `rikka.shizuku` | 2 | ? | unknown |  |
| `com.topjohnwu` | 1 | ? | unknown |  |
| `kotlinx.coroutines` | 4 | tokio, rayon | partial | suspend functions stay in Kotlin in phase 1 |

## Blocked

- `app/src/debug/java/com/fishbot/capture/`: `android.content` has no Rust equivalent.
- `app/src/debug/java/com/fishbot/control/`: `android.content` has no Rust equivalent.
- `app/src/debug/java/com/fishbot/overlay/`: `android.annotation` has no Rust equivalent.
- `app/src/debug/java/com/fishbot/ui/`: `android.annotation` has no Rust equivalent.
- `app/src/main/java/com/fishbot/`: `android.app` has no Rust equivalent.
- `app/src/main/java/com/fishbot/capture/`: `android.animation` has no Rust equivalent.
- `app/src/main/java/com/fishbot/control/`: `android.content` has no Rust equivalent.
- `app/src/main/java/com/fishbot/input/`: `android.content` has no Rust equivalent.
- `app/src/release/java/com/fishbot/capture/`: `android.content` has no Rust equivalent.
- `app/src/release/java/com/fishbot/control/`: `android.content` has no Rust equivalent.

## Risk guide

- **String offsets and slicing** (High): Rust slices strings at UTF-8 byte offsets that fall on character boundaries. Convert offsets from the source's indexing units as needed and test with non-ASCII text.
- **Dynamic typing** (Medium): Values whose shape is checked at runtime need an explicit Rust enum or `serde_json::Value`.
- **Exceptions** (Low): Represent source exceptions with `Result`. Preserve the original exception type and message when errors cross the bridge.
- **Class inheritance** (Medium): Class hierarchies become traits plus composition; `instanceof` checks become enums.
- **Reflection and prototypes** (Medium): Proxy, Reflect, Symbol and prototype tricks need a redesign, not a translation.
- **Callback-shaped APIs** (Medium): Function-typed parameters and methods cross the bridge on every call. Keep boundaries coarse: pass data in, get data out.
- **Integer width and overflow** (Medium): Python ints never overflow; C, Go and Java ints wrap or are undefined on overflow. Pick i64, i128 or a bignum crate deliberately, and use wrapping_* where the source wraps.
- **Division and modulo** (Medium): Kotlin integer `/` and `%` truncate toward zero and the remainder takes the sign of the dividend, like Rust: do not add a floor correction or switch to `div_euclid`, each changes some results when an operand is negative. An integer zero divisor throws ArithmeticException: return `Err`, since `wrapping_div` panics on it too. `MIN_VALUE / -1` wraps to `MIN_VALUE` and `MIN_VALUE % -1` is 0, where Rust panics: use `wrapping_div` and `wrapping_rem` at the source's width (`i32` for an int, short or byte, since Java and Kotlin divide those as int, and `i64` for a long). Float division by zero gives an infinity or NaN, as in Rust.
- **Concurrency** (Medium): Threads, goroutines and locks need a design in Rust (channels, Send/Sync), not a line-by-line translation; keep concurrency in the caller where possible.
- **Null references** (Medium): Any reference may be null in the source: decide per parameter whether it is `Option` and what null means, instead of mapping every value to `Option`.
- **Clock and random numbers** (Low): Results that depend on the time or on random numbers differ on every run, so a recording cannot pin them down, and `record` cannot fix the clock or the seed of a Kotlin original. `bridge` keeps a function that takes nothing and reads the clock or randomness in Kotlin, since its one recorded case is one moment. For the others, pass the time and the seed in as parameters, so the same arguments give the same result in the original and in the port.
- **Global and app state** (Medium): The result depends on state the running app owns: a singleton reached through a static accessor (`LocaleManager.instance()`, `getInstance()`) or a static field that changes. A port has no such state to read, so `bridge` keeps a function that reads it, directly or through the unit's other functions, in the original. Port the pure part with that state as parameters (the locale, the visitor id) and leave the read in the caller.
