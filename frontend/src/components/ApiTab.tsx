import React, { useState } from 'react';

interface Endpoint {
  httpMethod: string;
  path: string;
  controllerClass: string;
  methodName: string;
  requestBodyType: string;
  responseType: string;
}

interface ScheduledJob {
  className: string;
  methodName: string;
  cron: string;
  fixedRate: string;
  fixedDelay: string;
}

interface KafkaListener {
  className: string;
  methodName: string;
  messageType: string;
  topics: string[];
}

interface ExternalCall {
  sourceComponent: string;
  owner: string;
  targetService: string;
  endpoint: string;
  httpMethod: string;
  clientType: string;
}

interface ApiTabProps {
  endpoints: Endpoint[];
  scheduledJobs: ScheduledJob[];
  kafkaListeners: KafkaListener[];
  externalServiceCalls: ExternalCall[];
}

export const ApiTab: React.FC<ApiTabProps> = ({ endpoints, scheduledJobs, kafkaListeners, externalServiceCalls }) => {
  const [filter, setFilter] = useState('');

  const filteredEndpoints = endpoints?.filter(e => {
    const search = filter.toLowerCase();
    return e.httpMethod.toLowerCase().includes(search) ||
           e.path.toLowerCase().includes(search) ||
           e.controllerClass.toLowerCase().includes(search) ||
           e.methodName.toLowerCase().includes(search);
  }) || [];

  return (
    <>
      <section className="panel two-column">
        <div>
            <div className="panel-header" id="endpoint-explorer-panel">
                <h2>Endpoint Explorer</h2>
                <span className="panel-kicker">HTTP map</span>
            </div>
            <div className="toolbar">
                <input
                        className="filter-input"
                        id="endpoint-filter"
                        type="search"
                        placeholder="Filter by path, method or handler"
                        value={filter}
                        onChange={(e) => setFilter(e.target.value)}
                />
            </div>
            <div className="table-scroll table-scroll-tall">
                <table>
                    <thead><tr><th>Method</th><th>Path</th><th>Handler</th><th>Request DTO</th><th>Response DTO</th></tr></thead>
                    <tbody>
                    {filteredEndpoints.map((endpoint, idx) => (
                      <tr key={idx}>
                          <td><span className={`method-pill is-${endpoint.httpMethod.toLowerCase()}`}>{endpoint.httpMethod}</span></td>
                          <td>{endpoint.path}</td>
                          <td>{endpoint.controllerClass}#{endpoint.methodName}</td>
                          <td>
                              <span className="dto-pill">{endpoint.requestBodyType || '-'}</span>
                          </td>
                          <td>
                              <span className="dto-pill is-response">{endpoint.responseType || '-'}</span>
                          </td>
                      </tr>
                    ))}
                    {filteredEndpoints.length === 0 && (
                      <tr><td colSpan={5}>No endpoints match.</td></tr>
                    )}
                    </tbody>
                </table>
            </div>
        </div>
        <div>
            <div className="panel-header" id="async-surface-panel">
                <h2>Async Surface</h2>
                <span className="panel-kicker">Jobs and Kafka</span>
            </div>
            <div className="table-scroll table-scroll-tall">
                <table>
                    <thead><tr><th>Kind</th><th>Class</th><th>Method</th><th>DTO / Payload</th><th>Detail</th></tr></thead>
                    <tbody>
                    {scheduledJobs?.map((job, idx) => (
                      <tr key={`job-${idx}`}>
                          <td><span className="mini-badge">Scheduled</span></td>
                          <td>{job.className}</td>
                          <td>{job.methodName}</td>
                          <td><span className="dto-pill">-</span></td>
                          <td>{job.cron || `${job.fixedRate}${job.fixedDelay}`}</td>
                      </tr>
                    ))}
                    {kafkaListeners?.map((listener, idx) => (
                      <tr key={`kafka-${idx}`}>
                          <td><span className="mini-badge is-kafka">Kafka</span></td>
                          <td>{listener.className}</td>
                          <td>{listener.methodName}</td>
                          <td><span className="dto-pill is-event">{listener.messageType || '-'}</span></td>
                          <td>{listener.topics?.join(', ')}</td>
                      </tr>
                    ))}
                    {(!scheduledJobs?.length && !kafkaListeners?.length) && (
                      <tr><td colSpan={5}>No jobs or Kafka listeners.</td></tr>
                    )}
                    </tbody>
                </table>
            </div>
        </div>
      </section>

      <section className="panel" id="microservice-dependency-panel">
        <div className="panel-header">
            <h2>Microservice Dependency Map</h2>
            <span className="panel-kicker">Feign, RestTemplate, WebClient</span>
        </div>
        {externalServiceCalls?.length > 0 ? (
          <div className="panel-scroll panel-scroll-medium">
              <div className="flow-list">
                  {externalServiceCalls.map((call, idx) => (
                    <article className="flow-edge flow-edge-rich" key={idx}>
                        <div className="flow-node from">
                            <strong>{call.sourceComponent}</strong>
                            <span>{call.owner}</span>
                        </div>
                        <span className="flow-arrow">→</span>
                        <div className="flow-node to">
                            <strong>{call.targetService}</strong>
                            <span>{call.endpoint || '-'}</span>
                        </div>
                        <div className="mapping-meta call-meta">
                            <span className={`method-pill is-${call.httpMethod?.toLowerCase()}`}>{call.httpMethod}</span>
                            <span className="mini-badge">{call.clientType}</span>
                        </div>
                    </article>
                  ))}
              </div>
          </div>
        ) : (
          <div className="empty-visual">
              <div className="empty-line"></div>
              <p>No outbound microservice calls detected yet.</p>
          </div>
        )}
      </section>
    </>
  );
};
