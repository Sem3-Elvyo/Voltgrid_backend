# Testing: what was run, and what was not

| Test | How to run | Result in the build sandbox |
|---|---|---|
| 57 unit checks (payment rules, card privacy, tiers, pricing, JSON, CSV receipt) | `./run-tests.sh` (first part) | **57 passed, 0 failed.** Output saved in `test/results/unit_tests_output.txt` |
| About 50 payment checks against real MySQL (top-up, declines saved as FAILED, pay-later, wallet rollback, refunds, promo once per driver) | `./run-tests.sh` (second part, uses database `voltgrid_test`) | **Not run.** The sandbox has no MySQL or JDBC driver, so it reports `SKIPPED`. Output in `test/results/db_tests_output.txt`. **Run it on your machine and keep the real output.** |
| Browser page against a mock API (33 checks: login, top-up UPI/card, decline, bad card, CSV download, pay-later, bad promo, admin refund, export, phone width, no console errors) | `node test/web-mock/mock_server.js web 8099` then `node test/web-mock/ui_test.js <folder for screenshots>` (needs Node + Playwright) | **33 passed.** This proves the page, not the Java server. |
| Real Java web handlers without a database: static files, `../` blocked, every payment endpoint answers 401 without login, JSON of a payment is valid | done by hand in the sandbox | passed |
| Java web server + page + real MySQL together | `./run-web.sh`, then click through `docs/DEMO_SCRIPT.md` | **Not run yet.** Do this before the viva. |

A skipped test is not a passed test. Do not say "tested against MySQL" in the viva until `db_tests_output.txt` on your machine shows the checks passing.
