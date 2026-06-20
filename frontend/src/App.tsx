import { useState, useEffect } from 'react'
import './index.css'
import { OverviewTab } from './components/OverviewTab';
import { ApiTab } from './components/ApiTab';
import { EntitiesTab } from './components/EntitiesTab';
import { DtoTab } from './components/DtoTab';
import { ConfigTab } from './components/ConfigTab';
import { BeanExplorer } from './components/BeanExplorer';

interface AnalysisSummary {
  projectName: string;
  buildTool: string;
  javaVersion: string;
  springBootVersion: string;
  beanCount: number;
  endpointCount: number;
  moduleCount: number;
  javaFileCount: number;
  scheduledJobCount: number;
  kafkaListenerCount: number;
  propertyCount: number;
}

interface AnalysisResult {
  summary: AnalysisSummary;
  beans: any[];
  endpoints: any[];
  entities: any[];
  dtos: any[];
  externalServiceCalls: any[];
  circularDependencies: any[];
  unusedBeans: any[];
  scheduledJobs: any[];
  kafkaListeners: any[];
  serviceDependencies: any[];
  propertyReferences: any[];
  properties: any[];
}

interface ModuleInfo {
  name: string;
  beanCount: number;
  endpointCount: number;
  entityCount: number;
  dtoCount: number;
}

interface State {
  stored?: any;
  result?: AnalysisResult;
  modules?: ModuleInfo[];
}

const NAV_ITEMS = [
  { id: 'overview', label: 'Overview', icon: '◈' },
  { id: 'beans', label: 'Beans', icon: '⬡' },
  { id: 'api', label: 'API', icon: '↗' },
  { id: 'entities', label: 'Entities', icon: '▣' },
  { id: 'dto', label: 'DTO', icon: '◇' },
  { id: 'config', label: 'Config', icon: '⚙' },
] as const;

function App() {
  const [state, setState] = useState<State | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [path, setPath] = useState('');
  const [activeView, setActiveView] = useState('overview');
  const [selectedModule, setSelectedModule] = useState<string | null>(null);
  const [moduleResult, setModuleResult] = useState<AnalysisResult | null>(null);
  const [loadingModule, setLoadingModule] = useState(false);

  const fetchState = async () => {
    try {
      const res = await fetch('http://localhost:8080/api/state');
      const data = await res.json();
      setState(data.stored ? data : null);
    } catch (e) {
      console.error("Failed to fetch state", e);
    }
  };

  useEffect(() => {
    fetchState();
  }, []);

  const handleAnalyze = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const res = await fetch('http://localhost:8080/api/analyze', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ path })
      });
      const data = await res.json();
      if (res.ok) {
        setState(data);
        setSelectedModule(null);
        setModuleResult(null);
      } else {
        setError(data.error || 'Failed to analyze project');
      }
    } catch (e: any) {
      setError(e.message);
    } finally {
      setLoading(false);
    }
  };

  const handleClear = async () => {
    await fetch('http://localhost:8080/api/clear', { method: 'POST' });
    setState(null);
    setSelectedModule(null);
    setModuleResult(null);
  };

  const handleSelectModule = async (moduleName: string) => {
    if (selectedModule === moduleName) {
      // Deselect — show all
      setSelectedModule(null);
      setModuleResult(null);
      return;
    }
    setSelectedModule(moduleName);
    setLoadingModule(true);
    try {
      const res = await fetch(`http://localhost:8080/api/modules/${encodeURIComponent(moduleName)}`);
      if (res.ok) {
        const data = await res.json();
        setModuleResult(data);
      }
    } catch (e) {
      console.error("Failed to fetch module data", e);
    } finally {
      setLoadingModule(false);
    }
  };

  // ── Welcome Screen ──
  if (!state || !state.stored) {
    return (
      <div className="welcome-shell">
        <div className="welcome-container">
          <div className="welcome-brand">
            <span className="brand-icon">◈</span>
            <span className="brand-name">Spring Anatomist</span>
          </div>
          <h1>Analyze your Spring Boot project</h1>
          <p className="welcome-desc">
            Visualize bean structure, endpoint surface, entity models and architectural risks across your microservices.
          </p>

          <form className="welcome-form" onSubmit={handleAnalyze}>
            <label className="field-label" htmlFor="project-path">Project root path</label>
            <div className="welcome-input-row">
              <input
                id="project-path"
                name="path"
                type="text"
                placeholder="/path/to/your/spring-boot-project"
                required
                value={path}
                onChange={e => setPath(e.target.value)}
              />
              <button type="submit" disabled={loading} className="btn-primary">
                {loading ? (
                  <span className="spinner" />
                ) : null}
                {loading ? 'Analyzing…' : 'Analyze'}
              </button>
            </div>
          </form>
          {error && <p className="notice error">{error}</p>}

          <div className="welcome-features">
            <div className="welcome-feature">
              <div className="feature-icon">⬡</div>
              <strong>Bean Graph</strong>
              <p>Controllers, services, repos and their dependency chains.</p>
            </div>
            <div className="welcome-feature">
              <div className="feature-icon">↗</div>
              <strong>HTTP Surface</strong>
              <p>Endpoints, async flows and external calls in one view.</p>
            </div>
            <div className="welcome-feature">
              <div className="feature-icon">⚠</div>
              <strong>Risk Signals</strong>
              <p>Cycles, unused beans and missing property refs.</p>
            </div>
          </div>
        </div>
      </div>
    );
  }

  // ── Dashboard ──
  const activeResult = moduleResult || state.result;
  const summary = activeResult?.summary;
  const modules = state.modules || [];
  const isMultiModule = modules.length > 1;

  return (
    <div className="app-layout">
      {/* Sidebar */}
      <aside className="sidebar">
        <div className="sidebar-brand">
          <span className="brand-icon">◈</span>
          <span className="brand-name">Anatomist</span>
        </div>

        {/* Module Selector — only for multi-module projects */}
        {isMultiModule && (
          <div className="sidebar-section">
            <div className="sidebar-section-title">Microservices</div>
            <div className="module-list">
              <button
                className={`module-item ${selectedModule === null ? 'is-active' : ''}`}
                onClick={() => { setSelectedModule(null); setModuleResult(null); }}
              >
                <span className="module-dot" style={{ background: 'var(--text-tertiary)' }} />
                <span className="module-name">All Services</span>
                <span className="module-count">{state.result?.beans?.length || 0}</span>
              </button>
              {modules.map((mod, idx) => (
                <button
                  key={mod.name}
                  className={`module-item ${selectedModule === mod.name ? 'is-active' : ''}`}
                  onClick={() => handleSelectModule(mod.name)}
                >
                  <span className="module-dot" style={{ background: MODULE_COLORS[idx % MODULE_COLORS.length] }} />
                  <span className="module-name">{mod.name}</span>
                  <span className="module-count">{mod.beanCount}</span>
                </button>
              ))}
            </div>
          </div>
        )}

        {/* Navigation */}
        <div className="sidebar-section">
          <div className="sidebar-section-title">Views</div>
          <nav className="sidebar-nav">
            {NAV_ITEMS.map(item => (
              <button
                key={item.id}
                className={`nav-item ${activeView === item.id ? 'is-active' : ''}`}
                onClick={() => setActiveView(item.id)}
              >
                <span className="nav-icon">{item.icon}</span>
                <span className="nav-label">{item.label}</span>
              </button>
            ))}
          </nav>
        </div>

        {/* Project Info */}
        <div className="sidebar-footer">
          <div className="sidebar-meta">
            <span>{state.result?.summary?.buildTool}</span>
            <span>Java {state.result?.summary?.javaVersion}</span>
            <span>Boot {state.result?.summary?.springBootVersion}</span>
          </div>
          <button onClick={handleClear} className="btn-clear">
            Clear Project
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <main className="main-content">
        {/* Header bar */}
        <header className="content-header">
          <div>
            <h1 className="page-title">
              {selectedModule || summary?.projectName || 'Project'}
            </h1>
            {selectedModule && (
              <span className="page-subtitle">Microservice view</span>
            )}
          </div>
          {loadingModule && <span className="spinner" />}
        </header>

        {/* Warnings */}
        {(activeResult?.circularDependencies?.length > 0 || activeResult?.unusedBeans?.length > 0) && (
          <div className="notice-stack">
            {activeResult?.circularDependencies?.length > 0 && (
              <p className="notice warning">{activeResult.circularDependencies.length} circular dependency chain(s)</p>
            )}
            {activeResult?.unusedBeans?.length > 0 && (
              <p className="notice warning">{activeResult.unusedBeans.length} unused bean(s)</p>
            )}
          </div>
        )}

        {/* Content */}
        <div className="content-body">
          {activeView === 'overview' && (
            <div className="view-panel" key="overview">
              <div className="summary-grid">
                <article className="metric-card" onClick={() => setActiveView('beans')}>
                  <span>Beans</span>
                  <strong>{summary?.beanCount ?? 0}</strong>
                  <small>Graph nodes</small>
                </article>
                <article className="metric-card" onClick={() => setActiveView('api')}>
                  <span>Endpoints</span>
                  <strong>{summary?.endpointCount ?? 0}</strong>
                  <small>HTTP surface</small>
                </article>
                <article className="metric-card" onClick={() => setActiveView('entities')}>
                  <span>Entities</span>
                  <strong>{activeResult?.entities?.length || 0}</strong>
                  <small>Persistence</small>
                </article>
                <article className="metric-card" onClick={() => setActiveView('dto')}>
                  <span>DTOs</span>
                  <strong>{activeResult?.dtos?.length || 0}</strong>
                  <small>Contracts</small>
                </article>
                <article className="metric-card">
                  <span>Modules</span>
                  <strong>{isMultiModule ? modules.length : (summary?.moduleCount ?? 0)}</strong>
                  <small>Build units</small>
                </article>
                <article className="metric-card">
                  <span>Java Files</span>
                  <strong>{summary?.javaFileCount ?? 0}</strong>
                  <small>Sources</small>
                </article>
              </div>

              <OverviewTab
                controllerCount={activeResult?.beans?.filter((b: any) => b.beanType === 'Controller' || b.beanType === 'RestController').length || 0}
                serviceCount={activeResult?.beans?.filter((b: any) => b.beanType === 'Service').length || 0}
                repositoryCount={activeResult?.beans?.filter((b: any) => b.beanType === 'Repository').length || 0}
                componentCount={activeResult?.beans?.filter((b: any) => b.beanType === 'Component').length || 0}
                configurationCount={activeResult?.beans?.filter((b: any) => b.beanType === 'Configuration' || b.beanType === 'SpringBootApplication').length || 0}
                circularDependencies={activeResult?.circularDependencies || []}
                unusedBeans={activeResult?.unusedBeans || []}
                missingPropertyReferences={activeResult?.propertyReferences?.filter((p: any) => !p.resolved) || []}
                serviceDependencies={activeResult?.serviceDependencies || []}
                projectId={state.stored?.projectId}
              />
            </div>
          )}

          {activeView === 'beans' && (
            <div className="view-panel" key="beans">
              <BeanExplorer beans={activeResult?.beans || []} />
            </div>
          )}

          {activeView === 'api' && (
            <div className="view-panel" key="api">
              <ApiTab
                endpoints={activeResult?.endpoints || []}
                scheduledJobs={activeResult?.scheduledJobs || []}
                kafkaListeners={activeResult?.kafkaListeners || []}
                externalServiceCalls={activeResult?.externalServiceCalls || []}
              />
            </div>
          )}

          {activeView === 'entities' && (
            <div className="view-panel" key="entities">
              <EntitiesTab entities={activeResult?.entities || []} />
            </div>
          )}

          {activeView === 'dto' && (
            <div className="view-panel" key="dto">
              <DtoTab dtos={activeResult?.dtos || []} />
            </div>
          )}

          {activeView === 'config' && (
            <div className="view-panel" key="config">
              <ConfigTab properties={activeResult?.properties || []} propertyReferences={activeResult?.propertyReferences || []} />
            </div>
          )}
        </div>
      </main>
    </div>
  );
}

const MODULE_COLORS = [
  '#58a6ff', '#3fb950', '#f0883e', '#bc8cff', '#f85149',
  '#d29922', '#79c0ff', '#56d364', '#ffa657', '#d2a8ff',
];

export default App;
