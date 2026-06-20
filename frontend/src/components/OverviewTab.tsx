import React from 'react';

interface Edge {
  fromService: string;
  toService: string;
  injectionType: string;
}

interface OverviewTabProps {
  controllerCount: number;
  serviceCount: number;
  repositoryCount: number;
  componentCount: number;
  configurationCount: number;
  circularDependencies: any[];
  unusedBeans: any[];
  missingPropertyReferences: any[];
  serviceDependencies: Edge[];
  projectId?: string;
}

export const OverviewTab: React.FC<OverviewTabProps> = ({
  controllerCount,
  serviceCount,
  repositoryCount,
  componentCount,
  configurationCount,
  circularDependencies,
  unusedBeans,
  missingPropertyReferences,
  serviceDependencies,
  projectId
}) => {
  return (
    <>
      <section className="visual-grid">
        <article className="panel stage-panel">
            <div className="panel-header">
                <h2>Architecture Lanes</h2>
                <span className="panel-kicker">Layer balance</span>
            </div>
            <div className="lanes">
                <div className="lane lane-controller is-clickable"><span>Controllers</span><strong>{controllerCount}</strong></div>
                <div className="lane lane-service is-clickable"><span>Services</span><strong>{serviceCount}</strong></div>
                <div className="lane lane-repository is-clickable"><span>Repositories</span><strong>{repositoryCount}</strong></div>
                <div className="lane lane-component is-clickable"><span>Components</span><strong>{componentCount}</strong></div>
                <div className="lane lane-config is-clickable"><span>Config</span><strong>{configurationCount}</strong></div>
            </div>
        </article>

        <article className="panel risk-panel">
            <div className="panel-header">
                <h2>Risk Signals</h2>
                <span className="panel-kicker">Static warnings</span>
            </div>
            <div className="risk-grid">
                <div className="risk-card">
                    <span>Cycles</span>
                    <strong>{circularDependencies?.length || 0}</strong>
                </div>
                <div className="risk-card">
                    <span>Unused Beans</span>
                    <strong>{unusedBeans?.length || 0}</strong>
                </div>
                <div className="risk-card">
                    <span>Missing Props</span>
                    <strong>{missingPropertyReferences?.length || 0}</strong>
                </div>
            </div>
        </article>
      </section>

      <section className="panel">
        <div className="panel-header">
            <h2>Service Dependency Graph</h2>
            {projectId && (
              <div className="export-links">
                  <a href={`http://localhost:8080/api/projects/${projectId}/export/json`}>JSON</a>
                  <a href={`http://localhost:8080/api/projects/${projectId}/export/openapi.json`}>OpenAPI JSON</a>
                  <a href={`http://localhost:8080/api/projects/${projectId}/export/openapi.yaml`}>OpenAPI YAML</a>
              </div>
            )}
        </div>
        {serviceDependencies?.length > 0 ? (
          <div className="panel-scroll panel-scroll-medium">
              <div className="flow-list">
                  {serviceDependencies.map((edge, idx) => (
                    <article className="flow-edge" key={idx}>
                        <span className="flow-node from">{edge.fromService}</span>
                        <span className="flow-arrow">→</span>
                        <span className="flow-node to">{edge.toService}</span>
                        <span className="mini-badge">{edge.injectionType}</span>
                    </article>
                  ))}
              </div>
          </div>
        ) : (
          <div className="empty-visual">
              <div className="empty-line"></div>
              <p>No service-to-service dependencies detected.</p>
          </div>
        )}
      </section>
    </>
  );
};
