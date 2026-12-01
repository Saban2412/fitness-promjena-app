# Desktop application testing

## FP-16 Trainer login and logout

| ID | Test scenario | Expected result | Actual result | Status |
|---|---|---|---|---|
| MT-01 | Application startup | Login view displayed | Login view displayed | OK |
| MT-02 | Empty credentials | Validation message | Validation message | OK |
| MT-03 | Missing password | Validation message | Validation message | OK |
| MT-04 | Invalid password | Login rejected | Login rejected | OK |
| MT-05 | Unknown account | Login rejected | Login rejected | OK |
| MT-06 | Valid trainer | Trainer home displayed | Trainer home displayed | OK |