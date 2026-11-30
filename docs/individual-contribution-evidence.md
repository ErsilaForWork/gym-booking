# Individual contribution evidence

This evidence is based on GitHub commit metadata and file-change summaries for `ErsilaForWork/gym-booking`. The team confirmed the current student-ID/account mapping in the root [README](../README.md): `24B032018` / `AsekeDev`, `24B031915` / `Isakhmet01`, `24B031770` / `Bibar1s`, `24B031845` / `kurbanbek31`, and `24B032022` / `ErsilaForWork`. The table below preserves the usernames recorded on the historical commits. The link between historical author `Ersilago1` and a current account is not independently established here. These materials support individual reports for the relevant students; they do not select one student as the sole report author.

| Area | Commit and recorded author | Changed files and relevant code sections |
| --- | --- | --- |
| Trainer catalog and profiles | [`449e8822e8cb8d005958476d0f56206a7da36aa5`](https://github.com/ErsilaForWork/gym-booking/commit/449e8822e8cb8d005958476d0f56206a7da36aa5) — `AsekeDev` | Added `TrainerCatalogController`, `TrainerCatalogService`, `TrainerCard`, `TrainerProfile`, and `TrainerCatalogServiceTest`; updated user/training/review repositories and `SecurityConfig`. Relevant sections: controller `catalog`/`profile`; service `catalog`, `profile`, rating filter; test cases in `TrainerCatalogServiceTest`. |
| Subscription plans and booking integration | [`003a096d0efaee0d8f0c5d1091f5bbefb758ac95`](https://github.com/ErsilaForWork/gym-booking/commit/003a096d0efaee0d8f0c5d1091f5bbefb758ac95) — `AsekeDev` | Added `SubscriptionController`, `SubscriptionPlanController`, subscription services/entities/repositories, and Flyway V8/V9; changed `TrainingService`, `BookingController`, booking/payment models and tests. Relevant sections: `SubscriptionService`, `SubscriptionPlanService`, booking methods in `TrainingService`; `SubscriptionAllocationTest`, `SubscriptionEligibilityTest`, `SubscriptionPlanServiceTest`, and `SubscriptionPurchaseServiceTest`. |
| Wallet/payment and booking integration | [`eee6cbb557f4e9382e3ba91052ad30fcea2fe4f4`](https://github.com/ErsilaForWork/gym-booking/commit/eee6cbb557f4e9382e3ba91052ad30fcea2fe4f4) — `Ersilago1` | Added `WalletController`, wallet/payment entities and services, Flyway V7; updated rewards, booking and training code. Relevant tests include `BookingPaymentServiceTest`, `PaymentConcurrencyTest`, `PaymentInputTest`, `WalletServiceTest`, `TrainerRewardsTest`, `BookingPaymentControllerTest`, and `TrainingPaymentTest`. |
| RU/KK/EN training localization | [`26a4f13d4e9e8e2eba754ed226e5d6473b107ef2`](https://github.com/ErsilaForWork/gym-booking/commit/26a4f13d4e9e8e2eba754ed226e5d6473b107ef2) — `Bibar1s` | Added `LocalizedText`, `TrainingLanguage`, and Flyway V6; changed training, booking, and trainer-profile mapping/controllers; added `TrainingLocalizationTest`. |
| Pagination, wallet and subscription unit tests | [`08f46c47d5e640e72f667c797af927b11fddf638`](https://github.com/ErsilaForWork/gym-booking/commit/08f46c47d5e640e72f667c797af927b11fddf638) — `kurbanbek31` | Public commit records additional unit-test work on pagination, wallet and subscriptions. The audit ran the full backend suite successfully (262 tests). |

## Bug-fix evidence

No commit in the reviewed commit list is clearly documented as a bug fix for the requested contribution areas. Feature commits and tests are evidence of implementation, not proof of a specific bug fix. Add a bug-fix entry only if a team member can point to a fix commit and its regression test.

## Manual confirmation needed

- Current student IDs, accounts and project-wide contributions are confirmed by the team in the README.
- Attach frontend repository/commit links for `Isakhmet01` and other frontend contributions; their absence from this backend history does not establish absence of work.
- Confirm historical/current account identity where commit metadata uses `Ersilago1`; repository ownership alone does not establish commit authorship.
- Add commit links and before/after evidence for any additional personal work; do not claim another author's commits.
