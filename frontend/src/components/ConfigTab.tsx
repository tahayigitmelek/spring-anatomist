import React from 'react';

interface Property {
  key: string;
  value: string;
  profile: string;
  usedBy: string[];
  sensitive: boolean;
}

interface MissingPropertyReference {
  key: string;
  referenceType: string;
  owner: string;
  sourcePath: string;
  resolved: boolean;
}

interface ConfigTabProps {
  properties: Property[];
  propertyReferences: MissingPropertyReference[];
}

export const ConfigTab: React.FC<ConfigTabProps> = ({ properties, propertyReferences }) => {
  const missingRefs = propertyReferences?.filter(p => !p.resolved) || [];

  return (
    <>
      <section className="panel">
        <div className="panel-header">
            <h2>Configuration Signals</h2>
            <span className="panel-kicker">Property usage</span>
        </div>
        <div className="table-scroll table-scroll-medium">
            <table>
                <thead><tr><th>Key</th><th>Value</th><th>Profile</th><th>Used By</th><th>Sensitive</th></tr></thead>
                <tbody>
                {properties?.map((property, idx) => (
                  <tr key={idx}>
                      <td>{property.key}</td>
                      <td>{property.sensitive ? '********' : property.value}</td>
                      <td>{property.profile}</td>
                      <td>{property.usedBy?.length > 0 ? property.usedBy.join(', ') : '-'}</td>
                      <td>{property.sensitive ? 'yes' : 'no'}</td>
                  </tr>
                ))}
                {(!properties || properties.length === 0) && (
                  <tr><td colSpan={5}>No configuration files found.</td></tr>
                )}
                </tbody>
            </table>
        </div>
      </section>

      <section className="panel">
        <div className="panel-header">
            <h2>Missing Property References</h2>
            <span className="panel-kicker">Broken config links</span>
        </div>
        <div className="table-scroll table-scroll-medium">
            <table>
                <thead><tr><th>Key</th><th>Type</th><th>Owner</th><th>Source</th></tr></thead>
                <tbody>
                {missingRefs.map((reference, idx) => (
                  <tr key={idx}>
                      <td>{reference.key}</td>
                      <td>{reference.referenceType}</td>
                      <td>{reference.owner}</td>
                      <td>{reference.sourcePath}</td>
                  </tr>
                ))}
                {missingRefs.length === 0 && (
                  <tr><td colSpan={4}>No missing property references detected.</td></tr>
                )}
                </tbody>
            </table>
        </div>
      </section>
    </>
  );
};
