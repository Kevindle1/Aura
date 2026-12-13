#!/usr/bin/env python3
"""Génère les jetons Kotlin (AURA TV) à partir de packages/design-tokens/tokens.json.

Le fichier généré ne doit pas être modifié à la main. Dart (mobile) sera ajouté avec l'app Flutter.
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
tokens = json.loads((ROOT / "packages/design-tokens/tokens.json").read_text())
OUT = ROOT / "apps/tv/core/designsystem/src/main/kotlin/com/aura/tv/designsystem/AuraTokens.kt"

def camel(s): return s[0].upper() + s[1:]
lines = [
    "// FICHIER GÉNÉRÉ par scripts/gen-tokens.py depuis packages/design-tokens/tokens.json — ne pas modifier.",
    "package com.aura.tv.designsystem", "",
    "import androidx.compose.ui.graphics.Color", "import androidx.compose.ui.unit.dp", "",
    "object AuraColors {",
]
for k, v in tokens["color"].items():
    lines.append(f"    val {camel(k)} = Color(0xFF{v.lstrip('#').upper()})")
lines += ["}", "", "object AuraSpacing {"]
for k, v in tokens["spacing"].items():
    lines.append(f"    val {k.upper()} = {v}.dp")
lines += ["}", "", "object AuraTvMetrics {"]
for k, v in tokens["tv"].items():
    lines.append(f"    const val {camel(k)}Float = {float(v)}f" if isinstance(v, float) else f"    val {camel(k)} = {v}.dp")
lines += ["}", "", "object AuraMotion {"]
for k, v in tokens["motion"].items():
    lines.append(f"    const val {camel(k)}Millis = {v}")
lines += ["}", "", "/** Spécification typographique brute ; le thème la convertit en TextStyle. */",
          "data class AuraTypeSpec(val size: Int, val line: Int, val weight: Int, val serif: Boolean, val tracking: Float)", "",
          "object AuraTvTypeSpecs {"]
for k, v in tokens["typography"]["tv"].items():
    lines.append(f"    val {camel(k)} = AuraTypeSpec({v['size']}, {v['line']}, {v['weight']}, {str(v['family']=='serif').lower()}, {float(v['tracking'])}f)")
lines += ["}", ""]
OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text("\n".join(lines))
print("écrit", OUT.relative_to(ROOT))
