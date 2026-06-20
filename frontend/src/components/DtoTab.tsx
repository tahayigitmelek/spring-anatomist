import React, { useState } from 'react';

interface DtoField {
  name: string;
  type: string;
}

interface DtoUsage {
  channel: string;
  direction: string;
  owner: string;
}

interface DtoModel {
  className: string;
  packageName: string;
  fields: DtoField[];
  usages: DtoUsage[];
}

interface DtoTabProps {
  dtos: DtoModel[];
}

const DtoCard: React.FC<{ dto: DtoModel }> = ({ dto }) => {
  const [fieldsVisible, setFieldsVisible] = useState(false);

  return (
    <article className="entity-card">
        <div className="entity-card-header" style={{ cursor: 'pointer' }} onClick={() => setFieldsVisible(!fieldsVisible)}>
            <div>
                <strong>{dto.className}</strong>
                <span>{dto.packageName}</span>
            </div>
            <span className="mini-badge">{dto.fields?.length || 0} fields</span>
        </div>
        {fieldsVisible && (
          <div className="entity-fields">
              {dto.fields?.map((field, idx) => (
                <div className="entity-field" key={idx}>
                    <div className="entity-field-main">
                        <strong>{field.name}</strong>
                        <span>{field.type}</span>
                    </div>
                </div>
              ))}
          </div>
        )}
    </article>
  );
};

export const DtoTab: React.FC<DtoTabProps> = ({ dtos }) => {
  return (
    <section className="panel two-column">
      <div>
          <div className="panel-header">
              <h2>DTO Explorer</h2>
              <span className="panel-kicker">Payload contracts</span>
          </div>
          {dtos?.length > 0 ? (
            <div className="panel-scroll panel-scroll-tall">
                <div className="entity-list">
                    {dtos.map((dto, idx) => (
                      <DtoCard key={idx} dto={dto} />
                    ))}
                </div>
            </div>
          ) : (
            <div className="empty-visual">
                <div className="empty-line"></div>
                <p>No DTOs detected from endpoints or Kafka listeners.</p>
            </div>
          )}
      </div>
      <div>
          <div className="panel-header">
              <h2>DTO Usage</h2>
              <span className="panel-kicker">Where contracts flow</span>
          </div>
          {dtos?.length > 0 ? (
            <div className="panel-scroll panel-scroll-tall">
                <div className="stack-list">
                    {dtos.map((dto, idx) => (
                      <div className="stack-item" key={idx}>
                          <strong>{dto.className}</strong>
                          <div className="usage-list">
                              {dto.usages?.map((usage, uIdx) => (
                                <div className="usage-row" key={uIdx}>
                                    <span className="mini-badge">{usage.channel}</span>
                                    <span className="dto-pill">{usage.direction}</span>
                                    <span>{usage.owner}</span>
                                </div>
                              ))}
                          </div>
                      </div>
                    ))}
                </div>
            </div>
          ) : (
            <div className="empty-visual">
                <div className="empty-line"></div>
                <p>No DTO usages detected.</p>
            </div>
          )}
      </div>
    </section>
  );
};
