# Results: apachecli

Budget 600 s; equal-instruction point = 77,912,715 instructions (lowest reached by any run).

| Version | Runs | Coverage at budget, median (min-max) | Coverage at equal instr., median | Triggers, median | Windows with gain / windows | LLM wait (s), median | Instr/s, median |
|---|---|---|---|---|---|---|---|
| A | 20 | 1317.0 (1300-1417) | 1317.0 | 0.0 | 0 / 0 | 0.0 | 215185.5 |
| C3 | 20 | 1317.0 (1300-1403) | 1317.0 | 31.0 | 18 / 613 | 271.9 | 145214.0 |
| D | 20 | 1360.0 (1303-1417) | 1339.0 | 48.5 | 22 / 988 | 0.0 | 230813.5 |
| E | 20 | 1389.0 (1306-1417) | 1317.0 | 50.0 | 29 / 1037 | 0.0 | 225248.5 |

Effect sizes (A12: chance a run of the first version beats a run of the second; 0.5 = no difference)

| Comparison | Coverage at budget | Coverage at equal instr. | Share of windows with gain |
|---|---|---|---|
| C3 vs D | 0.34 | 0.47 | 0.59 |
| C3 vs E | 0.26 | 0.38 | 0.54 |
| C3 vs A | 0.46 | 0.56 | n/a |
| D vs A | 0.64 | 0.61 | n/a |
| E vs A | 0.67 | 0.65 | n/a |
