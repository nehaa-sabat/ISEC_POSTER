# Results: apachecli

Budget 600 s; equal-instruction point = 44,963,919 instructions (lowest reached by any run).

| Version | Runs | Coverage at budget, median (min-max) | Coverage at equal instr., median | Triggers, median | Windows with gain / windows | LLM wait (s), median | Instr/s, median |
|---|---|---|---|---|---|---|---|
| A | 5 | 1346 (1300-1403) | 1303 | 0 | 0 / 0 | 0.0 | 255964 |
| C | 5 | 1346 (1300-1375) | 1303 | 31 | 0 / 154 | 273.7 | 152005 |
| C2 | 5 | 1317 (1300-1403) | 1303 | 33 | 1 / 163 | 311.4 | 158964 |
| C3 | 5 | 1378 (1303-1403) | 1375 | 30 | 7 / 147 | 341.4 | 142257 |
| C3L | 5 | 1346 (1300-1389) | 1346 | 17 | 5 / 80 | 463.5 | 78269 |
| D | 5 | 1403 (1349-1417) | 1303 | 56 | 9 / 279 | 0.0 | 263182 |
| E | 5 | 1400 (1317-1406) | 1317 | 61 | 9 / 297 | 0.0 | 265752 |

Effect sizes (A12: chance a run of the first version beats a run of the second; 0.5 = no difference)

| Comparison | Coverage at budget | Coverage at equal instr. | Share of windows with gain |
|---|---|---|---|
| C vs D | 0.16 | 0.48 | 0.10 |
| C vs E | 0.12 | 0.24 | 0.00 |
| C vs A | 0.40 | 0.42 | n/a |
| C2 vs D | 0.10 | 0.60 | 0.16 |
| C2 vs E | 0.18 | 0.40 | 0.08 |
| C2 vs A | 0.38 | 0.54 | n/a |
| C2 vs C | 0.46 | 0.64 | 0.60 |
| C3 vs D | 0.26 | 0.76 | 0.64 |
| C3 vs E | 0.22 | 0.60 | 0.88 |
| C3 vs A | 0.50 | 0.70 | n/a |
| C3 vs C2 | 0.66 | 0.70 | 1.00 |
| C3L vs D | 0.16 | 0.64 | 0.64 |
| C3L vs E | 0.16 | 0.58 | 0.60 |
| C3L vs A | 0.40 | 0.60 | n/a |
| C3L vs C3 | 0.42 | 0.50 | 0.52 |
| D vs A | 0.80 | 0.48 | n/a |
| E vs A | 0.70 | 0.60 | n/a |
