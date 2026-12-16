# Testing: what was run, and what was not

| Test | How to run | Result in the build sandbox |
|---|---|---|
| 51 unit checks (payment rules, card privacy, tiers, pricing, helpers, CSV receipt) | `run-tests.bat` / `./run-tests.sh` (first part) | **51 passed, 0 failed.** Output saved in `test/results/unit_tests_output.txt` |
| About 50 payment checks against real MySQL (top-up, declines saved as FAILED, pay-later, wallet rollback, refunds, promo once per driver) | same command (second part, uses database `voltgrid_test`, never your real `voltgrid`) | **Not run.** The sandbox has no MySQL, so it reports `SKIPPED`. Output in `test/results/db_tests_output.txt`. **Run it on your machine and keep the real output.** |
| The terminal menus with real MySQL | `run.bat`, follow `docs/DEMO_SCRIPT.md` | **Not run in the sandbox.** Do this before the viva. |

A skipped test is not a passed test. Do not say "tested against MySQL" in the viva until `db_tests_output.txt` on your machine shows the checks passing.
