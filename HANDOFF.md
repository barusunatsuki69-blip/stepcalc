# StepCalc - handoff notes

Android calculator with step-by-step solutions and explanations (Italiano / English, switchable in the app).
Kotlin + Jetpack Compose. GitHub Actions builds the release APK and publishes it to the latest release:
https://github.com/barusunatsuki69-blip/stepcalc/releases/download/latest/StepCalc.apk (public repo: the link works without logging in).

Goal: cover Italian high-school maths (all years; the last year's analysis is the priority) plus useful extras.
Everything is free and offline. Steps come from a rule-based engine, so they are always mathematically correct;
unsupported cases say so instead of guessing. Do NOT use AI models to produce the maths.

## Layout
- app/src/main/java/com/stepcalc/app/MainActivity.kt - Compose UI: mode chips, expression display with cursor, keypad (2 pages), steps view, history, IT/EN switch, DEG/RAD.
- app/src/main/java/com/stepcalc/app/engine/ - pure Kotlin engine (no Android imports):
  - Rational.kt exact fractions (BigInteger); Expr.kt expression tree + text printer (Fmt.italian picks sen/tg/arcsen...)
  - Parser.kt (IT/EN function names, implicit multiplication, ; separates function arguments), Eval.kt numeric evaluation
  - Simp.kt simplifier (like terms, powers, radicals, expand); Poly.kt polynomials over Q, rational roots, factoring, rational functions, finalForm/factoredForm
  - Steps.kt Step, StepLog, Solution and Tx = every step text (4 strings: titleIt, titleEn, explanationIt, explanationEn; {0},{1} placeholders)
  - Derive.kt derivatives with steps; Solve.kt equations with steps (linear, quadratic, biquadratic, binomial, Ruffini, rational equations with domain check, numeric fallback) and factor steps
  - Engine.kt public API: calc, simplify, expand, factor, derive, solve
- tests/EngineSelfTest.kt - numeric self-test (derivatives vs finite differences, roots by substitution, every step key must exist in Tx).
- .github/workflows/build.yml - gradle assembleRelease, signed with a key restored from the Actions secrets KS_B64 and KS_PASS (the keystore itself is never committed), version code = run number (updates install over old builds).

## Testing the engine without Android (needs a JRE)
    curl -L -o kc.zip https://github.com/JetBrains/kotlin/releases/download/v1.9.24/kotlin-compiler-1.9.24.zip && unzip kc.zip
    kotlinc/bin/kotlinc app/src/main/java/com/stepcalc/app/engine/*.kt tests/EngineSelfTest.kt -d out.jar
    java -Dfile.encoding=UTF-8 -cp out.jar:kotlinc/lib/kotlin-stdlib.jar EngineSelfTestKt
Expect bad=0 at the end.

## Conventions
- A step is log.add(key, args, mathLines). Add the texts to Tx. The engine output depends on Fmt.italian; the UI recomputes when the language changes.
- Log nested sub-steps with log.depth++ / log.depth-- (the UI indents them).
- Printing uses ASCII "-"; the UI turns " - " into a real minus sign.
- Add new self-test cases whenever a feature is added.

## Roadmap (staged)
1. DONE: calculator, simplify, expand, factor (Ruffini), derivatives (all rules), equations (linear, quadratic, biquadratic, Ruffini, rational, numeric fallback).
2. Limits with steps, function study (domain, symmetry, intercepts, sign, asymptotes, f', f'', extrema, inflection, graph), inequalities, systems.
3. Integrals (table, substitution, by parts, partial fractions), definite integrals, areas, volumes of revolution, improper integrals.
4. Trigonometry (exact values, identities, goniometric equations), exponential/log equations, absolute value and irrational equations, analytic geometry (lines, conics), sequences.
5. Probability and statistics (combinatorics, binomial, normal, Bayes), complex numbers, matrices, 3D analytic geometry, first-order differential equations, numerical methods.
6. Extras: unit and base converters, graphs, history export.

## Known limitations
- Numeric fallback reports roots in [-50, 50] only (max 12); touching (even multiplicity) roots of non-polynomials are missed.
- No complex numbers yet; equations with parameters (letters other than the unknown) are not supported yet.
- Trigonometric exact values (sin(pi/6) = 1/2) are not simplified yet.
