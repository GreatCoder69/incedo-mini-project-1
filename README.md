# InceVault

A banking demo built with Angular, Spring Boot, and PostgreSQL. All transactions use simulated funds.

## Use the live demo

Open [InceVault](https://northstar-banking-virid.vercel.app). The home URL opens the sign-in page.

- **Customer** · You can create your own account. Select **Create a customer profile** on the sign-in page, register with a fictional name and email, and sign in with the password you chose. You can then open Savings or Current accounts, move demo funds, and view your statements.
- **Administrator** · Since this is a demo project, the admin password is provided for dashboard review. Sign in with `admin@northstar.demo` and password `IncedoAdminNorthstar!2026` to review account management, monthly savings interest, and transaction-volume reports.
- **Demo video** · [Google Drive link (placeholder)](https://drive.google.com/file/d/REPLACE_WITH_DEMO_VIDEO_ID/view)

## Run locally on Windows

Install JDK 21+ and Node.js 24 LTS. From the repository root, run the following command. The first run downloads dependencies and sets up local PostgreSQL.

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\Start-Local.ps1
```

Open [localhost](http://127.0.0.1:8080). Create your own customer profile, or sign in to the seeded local demo as `aarav@northstar.demo` or `admin@northstar.demo` with the local-only password `Northstar!2026`. Run `Stop-Local.ps1` to stop local services. After code changes, stop them first and pass `-Rebuild` to `Start-Local.ps1`.

## If the hosted page is blank or slow

1. Open the [backend health check](https://northstar-banking-2zcz.onrender.com/actuator/health) to wake Render. Wait for `"status":"UP"`, then refresh the [InceVault login page](https://northstar-banking-virid.vercel.app/login).
2. If the backend stays unhealthy and you have deployment access, open the [Render service](https://dashboard.render.com/web/srv-dchadj2vcj2c73afhdv0) and choose **Manual Deploy → Restart service**. Wait for the health check to return `UP`, then sign in again. Account records are stored in Neon.

[Architecture](docs/architecture.md) · [Deployment](docs/deployment.md)
