# InceVault

A banking demo built with Angular, Spring Boot, and PostgreSQL. All transactions use simulated funds.

## Use the live demo

Open [InceVault](https://northstar-banking-virid.vercel.app). The home URL opens the sign-in page.

| Role | Email | Password |
| --- | --- | --- |
| Customer | `aarav@northstar.demo` | Reviewer password supplied separately |
| Administrator | `admin@northstar.demo` | Admin password supplied separately |

- **Customer** · Create a profile or sign in. Open a Savings or Current account, move demo funds, and view the statement.
- **Administrator** · Manage account status and open **Reports** for monthly savings interest and the top accounts by transaction volume.

## Run locally on Windows

Install JDK 21+ and Node.js 24 LTS. From the repository root, run the following command. The first run downloads dependencies and sets up local PostgreSQL.

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\Start-Local.ps1
```

Open [localhost](http://127.0.0.1:8080). Use either email above with the local-only password `Northstar!2026`. Run `Stop-Local.ps1` to stop local services. After code changes, stop them first and pass `-Rebuild` to `Start-Local.ps1`.

## If the hosted page is blank or slow

1. Open the [backend health check](https://northstar-banking-2zcz.onrender.com/actuator/health) to wake Render. Wait for `"status":"UP"`, then refresh the [InceVault login page](https://northstar-banking-virid.vercel.app/login).
2. If the backend stays unhealthy and you have deployment access, open the [Render service](https://dashboard.render.com/web/srv-dchadj2vcj2c73afhdv0) and choose **Manual Deploy → Restart service**. Wait for the health check to return `UP`, then sign in again. Account records are stored in Neon.

[Architecture](docs/architecture.md) · [Deployment](docs/deployment.md)
