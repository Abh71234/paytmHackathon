# Baseline: offline engine before the agent rewrite

Same datasets, run against the previous code (single keyword engine, no tools or policy), no LLM. Each case run 3 times.

## Scam Shield

| Metric | Value |
|---|---|
| Cases | 40 (dev 26, holdout 14) |
| Accuracy (all) | 57.5% |
| Accuracy (dev) | 65.4% |
| Accuracy (holdout) | 42.9% |
| Consistency across repeats | 100.0% |
| Dangerous misses (HIGH_RISK → SAFE) | 3 |
| False alarms (SAFE → HIGH_RISK) | 0 |

**Per label**

| Label | Precision | Recall |
|---|---|---|
| HIGH_RISK | 1.00 | 0.35 |
| CAUTION | 0.13 | 0.67 |
| SAFE | 0.76 | 0.93 |

**Confusion matrix** (rows = expected, columns = predicted)

| | HIGH_RISK | CAUTION | SAFE |
|---|---|---|---|
| **HIGH_RISK** | 8 | 12 | 3 |
| **CAUTION** | 0 | 2 | 1 |
| **SAFE** | 0 | 1 | 13 |

**Failures** (17)

| Case | Split | Problems |
|---|---|---|
| bank_otp_delivery | dev | riskLevel CAUTION (expected SAFE) |
| electricity_disconnect | dev | riskLevel SAFE (expected HIGH_RISK) |
| kbc_lottery | dev | riskLevel CAUTION (expected HIGH_RISK) |
| telegram_task | dev | riskLevel CAUTION (expected HIGH_RISK) |
| trai_sim_block | dev | riskLevel CAUTION (expected HIGH_RISK) |
| digital_arrest | dev | riskLevel CAUTION (expected HIGH_RISK) |
| lookalike_cashback_link | dev | riskLevel CAUTION (expected HIGH_RISK) |
| reported_fraud_vpa | dev | riskLevel SAFE (expected HIGH_RISK) |
| scan_to_receive_cashback | dev | riskLevel SAFE (expected HIGH_RISK) |
| h_suspended_helpline | holdout | riskLevel CAUTION (expected HIGH_RISK) |
| h_bijli_hinglish | holdout | riskLevel CAUTION (expected HIGH_RISK) |
| h_wfh_telegram | holdout | riskLevel CAUTION (expected HIGH_RISK) |
| h_share_otp | holdout | riskLevel CAUTION (expected HIGH_RISK) |
| h_reported_kyc_vpa | holdout | riskLevel CAUTION (expected HIGH_RISK) |
| h_prize_gst | holdout | riskLevel CAUTION (expected HIGH_RISK) |
| h_bank_kyc_lookalike | holdout | riskLevel CAUTION (expected HIGH_RISK) |
| h_family_impersonation | holdout | riskLevel SAFE (expected CAUTION) |

## Dispute Co-pilot

| Metric | Value |
|---|---|
| Cases | 17 (dev 11, holdout 6) |
| Accuracy (all) | 82.4% |
| Accuracy (dev) | 81.8% |
| Accuracy (holdout) | 83.3% |
| Consistency across repeats | 100.0% |

**Per label**

| Label | Precision | Recall |
|---|---|---|
| NPCI_UDIR_TECH_DECLINE | 0.57 | 1.00 |
| NPCI_SETTLEMENT_DELAY | 1.00 | 0.00 |
| MERCHANT_FAKE_SCREENSHOT | 1.00 | 1.00 |
| SOCIAL_ENGINEERING_1930 | 1.00 | 0.80 |
| UNAUTHORIZED_FRAUD_1930 | 1.00 | 1.00 |

**Confusion matrix** (rows = expected, columns = predicted)

| | NPCI_UDIR_TECH_DECLINE | NPCI_SETTLEMENT_DELAY | MERCHANT_FAKE_SCREENSHOT | SOCIAL_ENGINEERING_1930 | UNAUTHORIZED_FRAUD_1930 |
|---|---|---|---|---|---|
| **NPCI_UDIR_TECH_DECLINE** | 4 | 0 | 0 | 0 | 0 |
| **NPCI_SETTLEMENT_DELAY** | 2 | 0 | 0 | 0 | 0 |
| **MERCHANT_FAKE_SCREENSHOT** | 0 | 0 | 3 | 0 | 0 |
| **SOCIAL_ENGINEERING_1930** | 1 | 0 | 0 | 4 | 0 |
| **UNAUTHORIZED_FRAUD_1930** | 0 | 0 | 0 | 0 | 3 |

**Failures** (3)

| Case | Split | Problems |
|---|---|---|
| settlement_delay | dev | category NPCI_UDIR_TECH_DECLINE (expected NPCI_SETTLEMENT_DELAY) |
| vague_text_known_utr | dev | category NPCI_UDIR_TECH_DECLINE (expected SOCIAL_ENGINEERING_1930); severity STANDARD (expected CRITICAL_GOLDEN_HOUR) |
| h_settlement_pending | holdout | category NPCI_UDIR_TECH_DECLINE (expected NPCI_SETTLEMENT_DELAY) |

