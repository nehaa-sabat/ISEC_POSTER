# Results: apachecli

Budget 600 s; equal-instruction point = 83,155,475 instructions (lowest reached by any run).

| Version | Runs | Coverage at budget, median (min-max) | Coverage at equal instr., median | Triggers, median | Windows with gain / windows | LLM wait (s), median | Instr/s, median |
|---|---|---|---|---|---|---|---|
| A | 5 | 1346 (1300-1403) | 1314 | 0 | 0 / 0 | 0.0 | 255964 |
| C | 5 | 1346 (1300-1375) | 1303 | 31 | 0 / 154 | 273.7 | 152005 |
| C2 | 5 | 1317 (1300-1403) | 1317 | 33 | 1 / 163 | 311.4 | 158964 |
| C3 | 5 | 1378 (1303-1403) | 1378 | 30 | 7 / 147 | 341.4 | 142257 |
| D | 5 | 1403 (1349-1417) | 1339 | 56 | 9 / 279 | 0.0 | 263182 |
| E | 5 | 1400 (1317-1406) | 1378 | 61 | 9 / 297 | 0.0 | 265752 |

Effect sizes (A12: chance a run of the first version beats a run of the second; 0.5 = no difference)

| Comparison | Coverage at budget | Coverage at equal instr. | Share of windows with gain |
|---|---|---|---|
| C vs D | 0.16 | 0.34 | 0.10 |
| C vs E | 0.12 | 0.08 | 0.00 |
| C vs A | 0.40 | 0.34 | n/a |
| C2 vs D | 0.10 | 0.42 | 0.16 |
| C2 vs E | 0.18 | 0.26 | 0.08 |
| C2 vs A | 0.38 | 0.48 | n/a |
| C2 vs C | 0.46 | 0.60 | 0.60 |
| C3 vs D | 0.26 | 0.60 | 0.64 |
| C3 vs E | 0.22 | 0.38 | 0.88 |
| C3 vs A | 0.50 | 0.58 | n/a |
| C3 vs C2 | 0.66 | 0.66 | 1.00 |
| D vs A | 0.80 | 0.56 | n/a |
| E vs A | 0.70 | 0.60 | n/a |
