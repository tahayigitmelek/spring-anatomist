import React, { useState } from 'react';

interface EntityField {
  name: string;
  type: string;
  id: boolean;
  relationType: string;
  columnName: string;
}

interface EntityRelation {
  targetEntity: string;
  relationType: string;
}

interface EntityModel {
  className: string;
  tableName: string;
  fields: EntityField[];
  repositories: string[];
  relations: EntityRelation[];
}

interface EntitiesTabProps {
  entities: EntityModel[];
}

const EntityCard: React.FC<{ entity: EntityModel }> = ({ entity }) => {
  const [fieldsVisible, setFieldsVisible] = useState(false);

  return (
    <article className="entity-card">
      <div className="entity-card-header" style={{ cursor: 'pointer' }} onClick={() => setFieldsVisible(!fieldsVisible)}>
          <div>
              <strong>{entity.className}</strong>
              <span>{entity.tableName}</span>
          </div>
          <span className="mini-badge">{entity.fields?.length || 0} fields</span>
      </div>
      {entity.repositories?.length > 0 && (
        <div className="entity-meta">
            <span>Repositories</span>
            <strong>{entity.repositories.join(', ')}</strong>
        </div>
      )}
      {fieldsVisible && (
        <div className="entity-fields">
            {entity.fields?.map((field, idx) => (
              <div className="entity-field" key={idx}>
                  <div className="entity-field-main">
                      <strong>{field.name}</strong>
                      <span>{field.type}</span>
                  </div>
                  <div className="entity-field-tags">
                      {field.id && <span className="mini-badge">ID</span>}
                      {field.relationType && <span className="mini-badge">{field.relationType}</span>}
                      {field.columnName !== field.name && <span className="mini-badge">{field.columnName}</span>}
                  </div>
              </div>
            ))}
        </div>
      )}
    </article>
  );
};

export const EntitiesTab: React.FC<EntitiesTabProps> = ({ entities }) => {
  const hasEntityRelations = entities?.some(e => e.relations && e.relations.length > 0);

  return (
    <section className="panel two-column">
      <div>
          <div className="panel-header">
              <h2>Entity Explorer</h2>
              <span className="panel-kicker">Persistence model</span>
          </div>
          {entities?.length > 0 ? (
            <div className="panel-scroll panel-scroll-tall">
                <div className="entity-list">
                    {entities.map((entity, idx) => (
                      <EntityCard key={idx} entity={entity} />
                    ))}
                </div>
            </div>
          ) : (
            <div className="empty-visual">
                <div className="empty-line"></div>
                <p>No JPA entities detected.</p>
            </div>
          )}
      </div>
      <div>
          <div className="panel-header">
              <h2>Entity Relations</h2>
              <span className="panel-kicker">JPA links</span>
          </div>
          {hasEntityRelations ? (
            <div className="panel-scroll panel-scroll-tall">
                <div className="flow-list">
                    {entities.filter(e => e.relations?.length > 0).map((entity, eIdx) => (
                      <article className="flow-edge" key={`rel-${eIdx}`}>
                          {entity.relations.map((relation, rIdx) => (
                            <div className="entity-relation-stack" key={`stack-${rIdx}`}>
                                <span className="flow-node from">{entity.className}</span>
                                <span className="flow-arrow">→</span>
                                <span className="flow-node to">{relation.targetEntity}</span>
                                <span className="mini-badge">{relation.relationType}</span>
                            </div>
                          ))}
                      </article>
                    ))}
                </div>
            </div>
          ) : (
            <div className="empty-visual">
                <div className="empty-line"></div>
                <p>No entity relations detected.</p>
            </div>
          )}
      </div>
    </section>
  );
};
