# Manual test evidence index — Assignment AH

**Run:** `MTR-20261214-01`  
Store screenshots locally under something like `evidence/MTR-20261214-01/` (do not commit secrets). List paths here.

| Evidence ID | Test ID | Type | Location / note | Secrets? |
|---|---|---|---|---|
| EV-ENV-01 | ENV-P0-01 | Command output | `docker compose ps` healthy | No |
| EV-ENV-02 | ENV-P0-02 | HTTP | liveness/readiness `{"status":"UP"}` | No |
| EV-ENV-03 | ENV-P0-03 | HTTP | `localhost:4200` → 200 | No |
| EV-AUTH-01 | AUTH-P0-01 | Screenshot | `evidence/auth and login/login.png` (Home after login) | No passwords in image |
