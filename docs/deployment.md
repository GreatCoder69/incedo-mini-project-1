# InceVault deployment

The public entry point is Vercel. It serves Angular and forwards `/api/*` to Spring Boot on Render. Spring Boot runs migrations and stores data in Neon PostgreSQL. The browser uses the Vercel origin for both the app and its API, including session cookies and CSRF protection.

The local PowerShell launcher keeps using local PostgreSQL and works with the placeholder `.env` in place. When setting up hosting, use `.env` as your private settings worksheet and `.env.example` as the versioned template. Fill the values locally and transfer the relevant entries to each provider as described below.

## 1. Push to your repository

Open the project folder and inspect the staged files before the first commit. `.env`, `.local`, dependencies, packaged builds, and test artifacts are ignored. After initializing Git, `git check-ignore .env .local/` should list both paths. Commit `.env.example`, the application source, the lockfile, `Dockerfile`, `render.yaml`, and `frontend/vercel.mjs`. Push to the Git repository you intend to connect to both providers. The GitHub workflow runs the PostgreSQL and browser suites and builds the Render image on a Linux runner.

## 2. Create the database on Neon

Create a fresh Neon project with PostgreSQL 17 or 18. In **Connect**, select the database and role and turn off connection pooling to copy the direct hostname. Set the following in `.env` using the values Neon provides:

| Setting | Value |
| --- | --- |
| `DB_URL` | `jdbc:postgresql://<direct-host>:5432/<database>?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory` |
| `DB_USER` | Neon role |
| `DB_PASSWORD` | Neon role password |

Store the password separately from the JDBC URL. The JDBC settings verify the Neon hostname using Java's trusted roots. Use a fresh database for the public demo, keeping your local customer and transaction data on your machine. [Neon TLS](https://neon.com/docs/connect/connect-securely) · [pgJDBC TLS](https://jdbc.postgresql.org/documentation/ssl/)

## 3. Deploy Spring Boot on Render

Connect the repository as a Blueprint using `render.yaml` or create a **Docker Web Service** with the repository root, `./Dockerfile`, **Free**, and a health check at `/actuator/health`. Supply `DB_URL`, `DB_USER`, and `DB_PASSWORD` as Render environment variables. Set unique `DEMO_PASSWORD` and `DEMO_ADMIN_PASSWORD` values with at least 12 characters and at most 72 UTF-8 bytes. Use different values for customers and administrators. On a fresh database these credentials seed the demo accounts on first startup. Existing users keep their stored passwords on subsequent deploys.

The Blueprint also enables secure cookies, demo seeding, and the historical interest example, and disables the interactive API docs. For a manually created service, copy these settings from `.env.example`. Render supplies `PORT` and Spring Boot binds to it automatically. Deploy and wait until the health check passes. Copy the resulting `https://…onrender.com` origin into `RENDER_BACKEND_URL` in `.env`. To verify the backend directly before proceeding, open `/actuator/health` on that origin and confirm `UP`.

## 4. Deploy Angular on Vercel

Import the same repository into Vercel. Set **Root Directory** to `frontend` and **Node.js Version** to 24.x. Set `RENDER_BACKEND_URL` in **Project → Settings → Environment Variables** for Production. Copy only that setting to Vercel. The build reads the origin from the provider environment, so changing it requires a new Vercel deployment. `vercel.mjs` installs locked dependencies, builds Angular, serves `dist/incevault/browser`, and applies the API and deep-link rewrites.

Open the stable **Production** domain from the Vercel project once the build finishes. Check it in a private browser window. If the browser lands on a Vercel access screen, check the project's production Deployment Protection settings and your team's requirements. Send reviewers the stable Vercel URL and the customer demo login. Share the administrator credentials privately with reviewers who need the admin workflows.

The Render Blueprint uses manual deploys. For future releases with API changes, deploy the compatible Render revision before promoting the corresponding Vercel build.

For the existing demo, keep using the [Vercel production domain](https://northstar-banking-virid.vercel.app) and the existing Render service. The deployed service slug and seeded `@northstar.demo` login addresses identify existing resources and accounts. The current Vercel project was deployed using the CLI from the contents of `frontend`, with the uploaded folder as the project root. The production domain redirects `/` to `/login`.

Vercel Hobby is for personal, non-commercial use. Check the plan eligibility for your submission before choosing Hobby. [Vercel Hobby](https://vercel.com/docs/plans/hobby)

## 5. Verify the public link

Work through the [release checklist](phase-5-acceptance.md). Render Free can sleep after 15 minutes of inactivity. If the first sign-in cannot reach the API, give Render time to wake and try again. A backend restart clears browser sessions, while database records remain in Neon. The interest job catches up at startup. [Render free-service limits](https://render.com/docs/free)

For a database backup, use a PostgreSQL 17 client against the direct host. Supply `PGHOST`, `PGDATABASE`, `PGUSER`, and `PGSSLMODE=verify-full` in the terminal. Set `PGSSLROOTCERT` to a trusted CA bundle on Windows or to `system` on a supported Unix client. Enter the password at the prompt. [Neon client TLS setup](https://neon.com/docs/connect/connect-securely)

```powershell
pg_dump -W --format=custom --no-owner --no-privileges --file .local/incevault.backup
```

Verify a restore into a separate empty database. Point the same connection settings to the verification database and run:

```powershell
pg_restore -W --exit-on-error --no-owner --no-privileges --dbname $env:PGDATABASE .local/incevault.backup
```

Keep the backup private and out of Git. Before sharing the app, confirm records survive a Render restart and the API remains accessible through Vercel. A rollback of the app image and a database restore are separate operations.
