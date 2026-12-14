# Doomless logo

**Idea:** a D cut into slats that get thinner until doom is gone, in the colours of Doctor Doom's cloak and armour.

## Which file to use
| Where | File |
|---|---|
| Light background | `svg/horizontal-color.svg` or `svg/stacked-color.svg` |
| Dark background | `svg/horizontal-on-dark.svg` or `svg/stacked-on-dark.svg` |
| Cloak green | the `-steel` versions |
| A photo | the `-white` versions |
| One-colour print | the `-black` versions |
| Symbol at 32 px or smaller | `svg/symbol-small-…` (four slats instead of five, wider gaps) |
| Android app icon | `android/res` (normal and themed icon) |
| Store or profile picture | `png/app-icon-square.png` (512 px, corners not rounded on purpose) |

## Colours
| Name | Hex | Use |
|---|---|---|
| Cloak | `#14573A` | Symbol on light, icon background |
| Steel | `#E3E9E6` | Symbol on the icon, logo on Cloak |
| Mint | `#4FBF87` | Symbol on dark |
| Ink | `#0B1F16` | Name on light, dark background |
| White | `#FFFFFF` | Name on dark |

## Rules
- Keep free space around the logo at least as wide as the D's first slat.
- Don't make the horizontal logo narrower than 120 px. Below that, use the symbol alone.
- Don't add a mask, hood or armour: the colours are the only nod to the film.
- Don't stretch it, tilt it, recolour single slats or flip the fade.

Everything is drawn by `logo/build_final.py`; run it again after changing a shape or colour.
