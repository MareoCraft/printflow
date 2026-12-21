# Deploying PrintFlow to Render (Docker)

Render deploys directly from a **Git repository** (GitHub, GitLab, or Bitbucket) using [`Dockerfile`](../Dockerfile) and [`render.yaml`](../render.yaml).

> **Important:** Render provides managed PostgreSQL, not MySQL. PrintFlow uses **MySQL 8** with Flyway, so connect an external MySQL 8 instance (e.g., **Aiven for MySQL**, **TiDB Cloud Serverless**, **Railway MySQL**, or **AWS RDS MySQL**).

---

## Step 1: Push Project to GitHub

```powershell
cd c:\Users\prath\OneDrive\Desktop\PrintFlow
git init
git add .
git commit -m "Initial PrintFlow SaaS release"
git branch -M main
git remote add origin https://github.com/<your-username>/printflow.git
git push -u origin main
```

## Step 2: Create Service on Render

1. Open https://dashboard.render.com/ and click **New → Blueprint** (or **New → Web Service**).
2. Connect your `printflow` GitHub repository.
3. Render automatically detects [`render.yaml`](../render.yaml) and [`Dockerfile`](../Dockerfile).
4. Set the required environment variables:
   - `DB_HOST` — your MySQL 8 host
   - `DB_PORT` — usually `3306` (or provider port)
   - `DB_NAME` — e.g. `printflow`
   - `DB_USERNAME` — MySQL user
   - `DB_PASSWORD` — MySQL password
   - `PRINTFLOW_SUPER_ADMIN_EMAIL` — your initial Super Admin email
   - `PRINTFLOW_SUPER_ADMIN_PASSWORD` — strong initial Super Admin password
   - `PRINTFLOW_FRONTEND_BASE_URL` — your Render URL (`https://printflow-backend.onrender.com`)
   - *(Note: `PRINTFLOW_JWT_SECRET` and `PRINTFLOW_CRYPTO_KEY` are auto-generated securely by Render.)*
5. Click **Apply / Deploy**.

## Step 3: Verify Deployment

- Health check: `https://<your-render-url>/api/v1/health`
- Landing page & PWA install: `https://<your-render-url>/`
- Register your first shop: `https://<your-render-url>/public/register.html`
- Point your local Windows Print Agent to Render:
  ```powershell
  $env:PRINTFLOW_SERVER_URL="https://<your-render-url>"
  $env:PRINTFLOW_AGENT_CODE="AG-XXXXXX"
  $env:PRINTFLOW_AGENT_API_KEY="pfa_..."
  java -jar printflow-agent\target\printflow-agent-0.1.0-SNAPSHOT.jar
  ```
