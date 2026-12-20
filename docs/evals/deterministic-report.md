# Kavach deterministic eval

No LLM: tools + policy only. Each case run 3 times.

## Scam Shield

| Metric | Value |
|---|---|
| Cases | 40 (dev 26, holdout 14) |
| Accuracy (all) | 95.0% |
| Accuracy (dev) | 100.0% |
| Accuracy (holdout) | 85.7% |
| Consistency across repeats | 100.0% |
| Dangerous misses (HIGH_RISK → SAFE) | 0 |
| False alarms (SAFE → HIGH_RISK) | 0 |

**Per label**

| Label | Precision | Recall |
|---|---|---|
| HIGH_RISK | 1.00 | 0.96 |
| CAUTION | 0.67 | 0.67 |
| SAFE | 0.93 | 1.00 |

**Confusion matrix** (rows = expected, columns = predicted)

| | HIGH_RISK | CAUTION | SAFE |
|---|---|---|---|
| **HIGH_RISK** | 22 | 1 | 0 |
| **CAUTION** | 0 | 2 | 1 |
| **SAFE** | 0 | 0 | 14 |

**Failures** (2)

| Case | Split | Problems |
|---|---|---|
| h_share_otp | holdout | riskLevel CAUTION (expected HIGH_RISK) |
| h_family_impersonation | holdout | riskLevel SAFE (expected CAUTION) |

## Dispute Co-pilot

| Metric | Value |
|---|---|
| Cases | 17 (dev 11, holdout 6) |
| Accuracy (all) | 100.0% |
| Accuracy (dev) | 100.0% |
| Accuracy (holdout) | 100.0% |
| Consistency across repeats | 100.0% |

**Per label**

| Label | Precision | Recall |
|---|---|---|
| NPCI_UDIR_TECH_DECLINE | 1.00 | 1.00 |
| NPCI_SETTLEMENT_DELAY | 1.00 | 1.00 |
| MERCHANT_FAKE_SCREENSHOT | 1.00 | 1.00 |
| SOCIAL_ENGINEERING_1930 | 1.00 | 1.00 |
| UNAUTHORIZED_FRAUD_1930 | 1.00 | 1.00 |

**Confusion matrix** (rows = expected, columns = predicted)

| | NPCI_UDIR_TECH_DECLINE | NPCI_SETTLEMENT_DELAY | MERCHANT_FAKE_SCREENSHOT | SOCIAL_ENGINEERING_1930 | UNAUTHORIZED_FRAUD_1930 |
|---|---|---|---|---|---|
| **NPCI_UDIR_TECH_DECLINE** | 4 | 0 | 0 | 0 | 0 |
| **NPCI_SETTLEMENT_DELAY** | 0 | 2 | 0 | 0 | 0 |
| **MERCHANT_FAKE_SCREENSHOT** | 0 | 0 | 3 | 0 | 0 |
| **SOCIAL_ENGINEERING_1930** | 0 | 0 | 0 | 5 | 0 |
| **UNAUTHORIZED_FRAUD_1930** | 0 | 0 | 0 | 0 | 3 |

**Failures** (0)

None.

