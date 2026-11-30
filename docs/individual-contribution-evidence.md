# Individual contribution evidence

This evidence is based on GitHub commit metadata and file-change summaries for `ErsilaForWork/gym-booking`. It identifies commit authors by GitHub username only. The assessment information identifies student ID `24B032018` for the individual report, but the matching GitHub username has not been confirmed; no commit below is attributed to that student without confirmation.

| Area | Commit and recorded author | Changed files and relevant code sections |
| --- | --- | --- |
| Trainer catalog and profiles | [`449e8822e8cb8d005958476d0f56206a7da36aa5`](https://github.com/ErsilaForWork/gym-booking/commit/449e8822e8cb8d005958476d0f56206a7da36aa5) — `AsekeDev` | Added `TrainerCatalogController`, `TrainerCatalogService`, `TrainerCard`, `TrainerProfile`, and `TrainerCatalogServiceTest`; updated user/training/review repositories and `SecurityConfig`. Relevant sections: controller `catalog`/`profile`; service `catalog`, `profile`, rating filter; test cases in `TrainerCatalogServiceTest`. |
| Subscription plans and booking integration | [`003a096d0efaee0d8f0c5d1091f5bbefb758ac95`](https://github.com/ErsilaForWork/gym-booking/commit/003a096d0efaee0d8f0c5d1091f5bbefb758ac95) — `AsekeDev` | Added `SubscriptionController`, `SubscriptionPlanController`, subscription services/entities/repositories, and Flyway V8/V9; changed `TrainingService`, `BookingController`, booking/payment models and tests. Relevant sections: `SubscriptionService`, `SubscriptionPlanService`, booking methods in `TrainingService`; `SubscriptionAllocationTest`, `SubscriptionEligibilityTest`, `SubscriptionPlanServiceTest`, and `SubscriptionPurchaseServiceTest`. |
| Wallet/payment and booking integration | [`eee6cbb557f4e9382e3ba91052ad30fcea2fe4f4`](https://github.com/ErsilaForWork/gym-booking/commit/eee6cbb557f4e9382e3ba91052ad30fcea2fe4f4) — `Ersilago1` | Added `WalletController`, wallet/payment entities and services, Flyway V7; updated rewards, booking and training code. Relevant tests include `BookingPaymentServiceTest`, `PaymentConcurrencyTest`, `PaymentInputTest`, `WalletServiceTest`, `TrainerRewardsTest`, `BookingPaymentControllerTest`, and `TrainingPaymentTest`. |
| RU/KK/EN training localization | [`26a4f13d4e9e8e2eba754ed226e5d6473b107ef2`](https://github.com/ErsilaForWork/gym-booking/commit/26a4f13d4e9e8e2eba754ed226e5d6473b107ef2) — `Bibar1s` | Added `LocalizedText`, `TrainingLanguage`, and Flyway V6; changed training, booking, and trainer-profile mapping/controllers; added `TrainingLocalizationTest`. |

## Bug-fix evidence

No commit in the reviewed commit list is clearly documented as a bug fix for the requested contribution areas. Feature commits and tests are evidence of implementation, not proof of a specific bug fix. Add a bug-fix entry only if a team member can point to a fix commit and its regression test.

## Manual confirmation needed

- Student ID: `24B032018` (provided for the individual report); matching GitHub username: TODO.
- Confirm which listed accounts belong to the assessment team and which commit(s) the reporting student authored.
- Add commit links and before/after evidence for any additional personal work; do not claim another author's commits.
