import { useCallback, useEffect, useMemo, useState } from "react";
import {
  apiRequest,
  jsonBody,
  type AuditEntry,
  type Environment,
  type FeatureFlag,
  type Organization,
} from "./api.js";

const TOKEN_KEY = "flagforge.accessToken";
const ENVIRONMENTS_KEY = "flagforge.savedEnvironments";

interface SavedEnvironment {
  id: string;
  name: string;
  key: string;
}

function readSavedEnvironments(): SavedEnvironment[] {
  try {
    return JSON.parse(localStorage.getItem(ENVIRONMENTS_KEY) ?? "[]") as SavedEnvironment[];
  } catch {
    return [];
  }
}

export default function App() {
  const [token, setToken] = useState(() => localStorage.getItem(TOKEN_KEY));
  const [organization, setOrganization] = useState<Organization | null>(null);
  const [organizations, setOrganizations] = useState<Organization[]>([]);
  const [environmentId, setEnvironmentId] = useState("");
  const [savedEnvironments, setSavedEnvironments] = useState(readSavedEnvironments);
  const [environment, setEnvironment] = useState<Environment | null>(null);
  const [flags, setFlags] = useState<FeatureFlag[]>([]);
  const [audits, setAudits] = useState<AuditEntry[]>([]);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [loading, setLoading] = useState(false);

  const loadWorkspace = useCallback(async (authToken: string) => {
    setLoading(true);
    setError("");
    try {
      const orgs = await apiRequest<Organization[]>("/organizations", { token: authToken });
      setOrganizations(orgs);
      setOrganization((current) => orgs.find((org) => org.id === current?.id) ?? orgs[0] ?? null);
    } catch (requestError) {
      setError(errorMessage(requestError));
      if (errorMessage(requestError).toLowerCase().includes("unauthenticated")) {
        localStorage.removeItem(TOKEN_KEY);
        setToken(null);
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (token) void loadWorkspace(token);
  }, [loadWorkspace, token]);

  useEffect(() => {
    if (token && organization) {
      void apiRequest<AuditEntry[]>(
        `/audit-logs?organizationId=${encodeURIComponent(organization.id)}`,
        { token },
      ).then(setAudits).catch((requestError: unknown) => setError(errorMessage(requestError)));
    } else {
      setAudits([]);
    }
  }, [organization, token]);

  const refreshFlags = useCallback(async () => {
    if (!token || !environmentId.trim()) return;
    setLoading(true);
    setError("");
    try {
      const result = await apiRequest<FeatureFlag[]>(
        `/environments/${encodeURIComponent(environmentId.trim())}/flags`,
        { token },
      );
      setFlags(result);
      const known = savedEnvironments.find((item) => item.id === environmentId.trim());
      setEnvironment(known ? {
        id: known.id,
        name: known.name,
        key: known.key,
        projectId: "",
        configVersion: 0,
      } : null);
    } catch (requestError) {
      setFlags([]);
      setEnvironment(null);
      setError(errorMessage(requestError));
    } finally {
      setLoading(false);
    }
  }, [environmentId, savedEnvironments, token]);

  const metrics = useMemo(() => ({
    total: flags.length,
    active: flags.filter((flag) => flag.enabled && !flag.archived).length,
    archived: flags.filter((flag) => flag.archived).length,
    changes: audits.length,
  }), [audits.length, flags]);

  function rememberEnvironment(item: SavedEnvironment) {
    setSavedEnvironments((previous) => {
      const next = [item, ...previous.filter((saved) => saved.id !== item.id)];
      localStorage.setItem(ENVIRONMENTS_KEY, JSON.stringify(next));
      return next;
    });
    setEnvironmentId(item.id);
    setEnvironment({
      id: item.id,
      name: item.name,
      key: item.key,
      projectId: "",
      configVersion: 0,
    });
  }

  function onAuthenticated(accessToken: string) {
    localStorage.setItem(TOKEN_KEY, accessToken);
    setToken(accessToken);
    setNotice("You're signed in. Choose an environment to load its flags.");
    setError("");
  }

  function signOut() {
    localStorage.removeItem(TOKEN_KEY);
    setToken(null);
    setOrganization(null);
    setOrganizations([]);
    setFlags([]);
    setEnvironment(null);
    setAudits([]);
    setNotice("");
  }

  if (!token) return <LoginScreen onAuthenticated={onAuthenticated} />;

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <a className="brand" href="#overview" aria-label="FlagForge home">
          <span className="brand-mark">F</span><span>flagforge</span>
        </a>
        <div className="workspace-label">WORKSPACE</div>
        <label className="org-select-label" htmlFor="organization">Organization</label>
        <select
          id="organization"
          value={organization?.id ?? ""}
          onChange={(event) => setOrganization(organizations.find((org) => org.id === event.target.value) ?? null)}
        >
          {organizations.length === 0 && <option value="">No organizations</option>}
          {organizations.map((org) => <option value={org.id} key={org.id}>{org.name}</option>)}
        </select>
        <nav className="side-nav" aria-label="Dashboard sections">
          <a className="selected" href="#overview"><span>◫</span> Overview</a>
          <a href="#flags"><span>⚑</span> Feature flags</a>
          <a href="#environments"><span>◉</span> Environments</a>
          <a href="#audit"><span>≡</span> Audit log</a>
          <a href="#analytics"><span>▥</span> Analytics</a>
        </nav>
        <div className="sidebar-bottom">
          <div className="avatar">FF</div>
          <div className="profile-copy"><strong>Workspace owner</strong><span>Signed in</span></div>
          <button className="icon-button" onClick={signOut} aria-label="Sign out" title="Sign out">↗</button>
        </div>
      </aside>

      <main className="main-panel">
        <header className="topbar">
          <div className="breadcrumbs">Workspace <span>/</span> Overview</div>
          <div className="topbar-actions"><span className="connection"><i /> API ready</span><button className="help-button">?</button></div>
        </header>
        <div className="page-content">
          <div className="page-heading" id="overview">
            <div>
              <p className="eyebrow">YOUR CONTROL ROOM</p>
              <h1>Good to see you<span className="heading-period">.</span></h1>
              <p className="subheading">Manage feature releases with confidence.</p>
            </div>
            <button className="button button-dark" onClick={() => void refreshFlags()} disabled={!environmentId || loading}>
              <span>↻</span> Refresh data
            </button>
          </div>

          {error && <div className="alert alert-error" role="alert">{error}<button onClick={() => setError("")}>×</button></div>}
          {notice && <div className="alert alert-success" role="status">{notice}<button onClick={() => setNotice("")}>×</button></div>}

          <section className="metric-grid" aria-label="Analytics summary">
            <MetricCard label="Total flags" value={metrics.total} caption="In selected environment" icon="⚑" tone="blue" />
            <MetricCard label="Currently active" value={metrics.active} caption="Enabled for evaluation" icon="◉" tone="green" />
            <MetricCard label="Archived" value={metrics.archived} caption="No longer in rotation" icon="▣" tone="purple" />
            <MetricCard label="Audit events" value={metrics.changes} caption="For selected organization" icon="↗" tone="orange" />
          </section>

          <section className="panel env-toolbar" id="environments">
            <div className="panel-heading">
              <div><p className="eyebrow">ENVIRONMENT</p><h2>{environment?.name ?? "Connect an environment"}</h2></div>
              <span className="version-pill">{environment ? `Config v${environment.configVersion || "—"}` : "No environment selected"}</span>
            </div>
            <div className="environment-controls">
              <label className="field-grow">
                <span>Environment ID</span>
                <input value={environmentId} onChange={(event) => setEnvironmentId(event.target.value)} placeholder="Paste an environment UUID" />
              </label>
              <button className="button button-primary" onClick={() => void refreshFlags()} disabled={!environmentId.trim() || loading}>Load flags</button>
            </div>
            {savedEnvironments.length > 0 && (
              <div className="saved-env-list">
                <span>Saved in this browser</span>
                {savedEnvironments.map((item) => (
                  <button className="saved-env" key={item.id} onClick={() => { setEnvironmentId(item.id); setEnvironment({ ...item, projectId: "", configVersion: 0 }); void apiRequest<FeatureFlag[]>(`/environments/${encodeURIComponent(item.id)}/flags`, { token }).then(setFlags).catch((e: unknown) => setError(errorMessage(e))); }}>
                    <span className="env-dot" />{item.name}<small>{item.key}</small>
                  </button>
                ))}
              </div>
            )}
          </section>

          <section className="panel" id="flags">
            <div className="section-title">
              <div><p className="eyebrow">RELEASE CONTROL</p><h2>Feature flags <span className="count-badge">{flags.length}</span></h2></div>
              <FlagCreateForm environmentId={environmentId} token={token} onCreated={(flag) => { setFlags((items) => [flag, ...items]); setNotice(`Flag “${flag.key}” created.`); }} onError={setError} />
            </div>
            {flags.length === 0 ? (
              <EmptyState title={environmentId ? "No flags in this environment" : "Your flags will appear here"} detail={environmentId ? "Create your first flag or choose a different environment." : "Load an environment to see and manage its feature flags."} />
            ) : (
              <div className="table-scroll">
                <table>
                  <thead><tr><th>FLAG</th><th>STATUS</th><th>ROLLOUT</th><th>VERSION</th><th>CONTROL</th></tr></thead>
                  <tbody>{flags.map((flag) => (
                    <tr key={flag.id}>
                      <td><div className="flag-name"><span className="flag-glyph">⚑</span><div><strong>{flag.name}</strong><code>{flag.key}</code></div></div></td>
                      <td><span className={`status-pill ${flag.archived ? "muted" : flag.enabled ? "on" : "off"}`}><i />{flag.archived ? "Archived" : flag.enabled ? "Enabled" : "Disabled"}</span></td>
                      <td><div className="rollout"><div><span style={{ width: `${flag.percentage}%` }} /></div><small>{flag.percentage}%</small></div></td>
                      <td><span className="version-cell">v{flag.version}</span></td>
                      <td><button className={`toggle ${flag.enabled && !flag.archived ? "checked" : ""}`} aria-label={`${flag.enabled ? "Disable" : "Enable"} ${flag.key}`} disabled={flag.archived} onClick={() => void apiRequest<FeatureFlag>(`/flags/${flag.id}`, { method: "PATCH", token, body: jsonBody({ expectedVersion: flag.version, enabled: !flag.enabled }) }).then((updated) => setFlags((items) => items.map((item) => item.id === updated.id ? updated : item))).catch((e: unknown) => setError(errorMessage(e)))}><span /></button></td>
                    </tr>
                  ))}</tbody>
                </table>
              </div>
            )}
          </section>

          <div className="lower-grid">
            <EnvironmentTools token={token} organizationId={organization?.id ?? ""} onEnvironmentCreated={(item) => { rememberEnvironment(item); setNotice(`Environment “${item.name}” created. Its SDK key is shown once below.`); }} onError={setError} />
            <section className="panel audit-panel" id="audit">
              <div className="section-title"><div><p className="eyebrow">ACTIVITY</p><h2>Recent audit events</h2></div><a className="text-link" href="#audit">View all <span>→</span></a></div>
              {audits.length === 0 ? <EmptyState title="Nothing to report yet" detail="Changes made in this organization will appear here." compact /> : (
                <ul className="audit-list">{audits.slice(0, 6).map((entry) => (
                  <li key={entry.id}><span className="audit-icon">{entry.action === "CREATE" ? "+" : "↻"}</span><div className="audit-copy"><strong>{entry.action.toLowerCase().replaceAll("_", " ")}</strong><span>{entry.resourceType.replaceAll("_", " ").toLowerCase()} · {shortId(entry.resourceId)}</span></div><time>{formatDate(entry.createdAt)}</time></li>
                ))}</ul>
              )}
            </section>
          </div>

          <section className="analytics-note" id="analytics">
            <div className="analytics-icon">▥</div>
            <div><strong>Analytics snapshot</strong><p>These counts are derived from the selected environment’s flags and the organization’s audit events. Evaluation event analytics are not exposed by the current API.</p></div>
            <span className="derived-tag">LIVE SUMMARY</span>
          </section>
          <footer>FlagForge <span>·</span> Feature management made clear.</footer>
        </div>
      </main>
    </div>
  );
}

function LoginScreen({ onAuthenticated }: { onAuthenticated: (token: string) => void }) {
  const [mode, setMode] = useState<"login" | "register">("login");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [organizationName, setOrganizationName] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    setLoading(true);
    setError("");
    try {
      const path = mode === "login" ? "/auth/login" : "/auth/register";
      const body = mode === "login" ? { email, password } : { email, password, organizationName };
      const result = await apiRequest<{ accessToken: string }>(path, { method: "POST", body: jsonBody(body) });
      onAuthenticated(result.accessToken);
    } catch (requestError) {
      setError(errorMessage(requestError));
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="login-screen">
      <div className="login-decoration"><span className="glow glow-a" /><span className="glow glow-b" /><div className="decor-grid" /></div>
      <section className="login-card">
        <a className="brand login-brand" href="#login"><span className="brand-mark">F</span><span>flagforge</span></a>
        <p className="eyebrow">FEATURE MANAGEMENT, REFINED</p>
        <h1>{mode === "login" ? "Welcome back." : "Build your workspace."}</h1>
        <p className="login-subtitle">{mode === "login" ? "Sign in to manage your feature releases." : "Create an owner account and get started."}</p>
        {error && <div className="alert alert-error" role="alert">{error}</div>}
        <form onSubmit={submit} className="login-form">
          <label><span>Email address</span><input type="email" autoComplete="email" required value={email} onChange={(event) => setEmail(event.target.value)} placeholder="you@company.com" /></label>
          <label><span>Password</span><input type="password" autoComplete={mode === "login" ? "current-password" : "new-password"} required value={password} onChange={(event) => setPassword(event.target.value)} placeholder="Enter your password" /></label>
          {mode === "register" && <label><span>Organization name</span><input required value={organizationName} onChange={(event) => setOrganizationName(event.target.value)} placeholder="Acme Inc." /></label>}
          <button className="button button-primary login-submit" disabled={loading}>{loading ? "Please wait…" : mode === "login" ? "Sign in" : "Create account"} <span>→</span></button>
        </form>
        <p className="login-switch">{mode === "login" ? "New to FlagForge?" : "Already have an account?"} <button onClick={() => { setMode(mode === "login" ? "register" : "login"); setError(""); }}>{mode === "login" ? "Create an account" : "Sign in"}</button></p>
        <div className="login-footnote"><span className="secure-icon">◇</span> Protected with secure token authentication</div>
      </section>
      <div className="login-caption">Control the rollout. Keep your momentum.</div>
    </main>
  );
}

function MetricCard({ label, value, caption, icon, tone }: { label: string; value: number; caption: string; icon: string; tone: string }) {
  return <article className="metric-card"><div className={`metric-icon ${tone}`}>{icon}</div><p>{label}</p><div className="metric-value">{value.toLocaleString()}</div><span>{caption}</span></article>;
}

function EmptyState({ title, detail, compact = false }: { title: string; detail: string; compact?: boolean }) {
  return <div className={`empty-state ${compact ? "compact" : ""}`}><div className="empty-art">✳</div><strong>{title}</strong><p>{detail}</p></div>;
}

function FlagCreateForm({ environmentId, token, onCreated, onError }: { environmentId: string; token: string; onCreated: (flag: FeatureFlag) => void; onError: (message: string) => void }) {
  const [open, setOpen] = useState(false);
  const [key, setKey] = useState("");
  const [name, setName] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    setBusy(true);
    try {
      const flag = await apiRequest<FeatureFlag>(`/environments/${encodeURIComponent(environmentId)}/flags`, { method: "POST", token, body: jsonBody({ key, name }) });
      onCreated(flag);
      setKey(""); setName(""); setOpen(false);
    } catch (e) { onError(errorMessage(e)); } finally { setBusy(false); }
  }

  return <div className="create-flag-wrap">
    <button className="button button-primary" disabled={!environmentId} onClick={() => setOpen(!open)}><span>＋</span> New flag</button>
    {open && <form className="create-flag-popover" onSubmit={(event) => void submit(event)}><strong>Create a flag</strong><label>Key<input required pattern="[a-zA-Z0-9._-]+" value={key} onChange={(event) => setKey(event.target.value)} placeholder="new-checkout" /></label><label>Name<input required value={name} onChange={(event) => setName(event.target.value)} placeholder="New checkout" /></label><button className="button button-primary" disabled={busy}>{busy ? "Creating…" : "Create flag"}</button></form>}
  </div>;
}

function EnvironmentTools({ token, organizationId, onEnvironmentCreated, onError }: { token: string; organizationId: string; onEnvironmentCreated: (item: SavedEnvironment) => void; onError: (message: string) => void }) {
  const [projectName, setProjectName] = useState("");
  const [projectKey, setProjectKey] = useState("");
  const [projectId, setProjectId] = useState("");
  const [environmentName, setEnvironmentName] = useState("");
  const [environmentKey, setEnvironmentKey] = useState("");
  const [sdkKey, setSdkKey] = useState("");
  const [busy, setBusy] = useState(false);

  async function createProject(event: React.FormEvent) {
    event.preventDefault();
    setBusy(true);
    try {
      const project = await apiRequest<{ id: string }>("/projects", { method: "POST", token, body: jsonBody({ organizationId, name: projectName, key: projectKey }) });
      setProjectId(project.id);
      setProjectName(""); setProjectKey("");
      onError("");
    } catch (e) { onError(errorMessage(e)); } finally { setBusy(false); }
  }

  async function createEnvironment(event: React.FormEvent) {
    event.preventDefault();
    setBusy(true);
    try {
      const result = await apiRequest<{ environment: Environment; sdkKey: string }>(`/projects/${encodeURIComponent(projectId)}/environments`, { method: "POST", token, body: jsonBody({ projectId, name: environmentName, key: environmentKey }) });
      setSdkKey(result.sdkKey);
      onEnvironmentCreated({ id: result.environment.id, name: result.environment.name, key: result.environment.key });
      setEnvironmentName(""); setEnvironmentKey("");
    } catch (e) { onError(errorMessage(e)); } finally { setBusy(false); }
  }

  return <section className="panel setup-panel">
    <div className="section-title"><div><p className="eyebrow">GET ORGANIZED</p><h2>Set up an environment</h2></div><span className="setup-step">01 / 02</span></div>
    <p className="panel-description">The backend exposes creation, but not project or environment listing. Save created environments here or paste an existing environment ID above.</p>
    {!projectId ? <form className="stack-form" onSubmit={(event) => void createProject(event)}>
      <div className="form-grid"><label>Project name<input required value={projectName} onChange={(event) => setProjectName(event.target.value)} placeholder="Web app" /></label><label>Project key<input required value={projectKey} onChange={(event) => setProjectKey(event.target.value)} placeholder="web-app" /></label></div>
      <button className="button button-outline" disabled={!organizationId || busy}>{busy ? "Creating…" : "Create project"} <span>→</span></button>
    </form> : <form className="stack-form" onSubmit={(event) => void createEnvironment(event)}>
      <div className="project-id-note"><span className="checkmark">✓</span><span>Project ready <code>{shortId(projectId)}</code></span><button type="button" onClick={() => setProjectId("")}>Change</button></div>
      <div className="form-grid"><label>Environment name<input required value={environmentName} onChange={(event) => setEnvironmentName(event.target.value)} placeholder="Production" /></label><label>Environment key<input required value={environmentKey} onChange={(event) => setEnvironmentKey(event.target.value)} placeholder="production" /></label></div>
      <button className="button button-outline" disabled={busy}>{busy ? "Creating…" : "Create environment"} <span>→</span></button>
    </form>}
    {sdkKey && <div className="sdk-key"><strong>Environment SDK key — copy it now</strong><code>{sdkKey}</code><small>The API returns this key only once. Store it securely.</small></div>}
  </section>;
}

function errorMessage(error: unknown): string {
  return error instanceof Error ? error.message : "Something went wrong. Please try again.";
}

function shortId(value: string): string {
  return value.length > 13 ? `${value.slice(0, 8)}…${value.slice(-4)}` : value;
}

function formatDate(value: string): string {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "—" : date.toLocaleDateString(undefined, { month: "short", day: "numeric" });
}
