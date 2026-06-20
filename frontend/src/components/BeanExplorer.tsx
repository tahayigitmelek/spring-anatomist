import React, { useState } from 'react';

interface BeanDependency {
  name: string;
  type: string;
  injectionType: string;
}

interface Bean {
  name: string;
  beanType: string;
  className: string;
  packageName: string;
  annotations: string[];
  profiles: string[];
  dependencies: BeanDependency[];
}

interface BeanExplorerProps {
  beans: Bean[];
}

export const BeanExplorer: React.FC<BeanExplorerProps> = ({ beans }) => {
  const [filterText, setFilterText] = useState('');
  const [filterType, setFilterType] = useState('');

  const filteredBeans = beans?.filter(bean => {
    const textMatch = filterText === '' || 
      `${bean.name} ${bean.className} ${bean.packageName} ${bean.beanType} ${(bean.annotations||[]).join(' ')} ${(bean.profiles||[]).join(' ')}`
      .toLowerCase().includes(filterText.toLowerCase());
      
    const typeMatch = filterType === '' || bean.beanType?.toLowerCase() === filterType.toLowerCase();
    
    return textMatch && typeMatch;
  }) || [];

  return (
    <>
      <div className="toolbar toolbar-split">
        <input
          className="filter-input"
          id="bean-filter"
          type="search"
          placeholder="Filter beans…"
          value={filterText}
          onChange={e => setFilterText(e.target.value)}
        />
        <select className="filter-select" id="bean-type-filter" value={filterType} onChange={e => setFilterType(e.target.value)}>
          <option value="">All types</option>
          <option value="controller">Controllers</option>
          <option value="restcontroller">RestControllers</option>
          <option value="service">Services</option>
          <option value="repository">Repositories</option>
          <option value="component">Components</option>
          <option value="configuration">Configuration</option>
          <option value="springbootapplication">SpringBootApplication</option>
        </select>
      </div>
      <div className="table-scroll table-scroll-tall">
        <table>
          <thead>
            <tr><th>Name</th><th>Type</th><th>Class</th><th>Dependencies</th><th>Profiles</th></tr>
          </thead>
          <tbody>
            {filteredBeans.map((bean, idx) => (
              <tr key={idx}>
                <td>{bean.name}</td>
                <td><span className="mini-badge">{bean.beanType}</span></td>
                <td style={{ color: 'var(--text-tertiary)', fontSize: '11px' }}>{bean.packageName}.<span style={{ color: 'var(--text-primary)' }}>{bean.className}</span></td>
                <td>
                  {(!bean.dependencies || bean.dependencies.length === 0) && (
                    <span style={{ color: 'var(--text-tertiary)' }}>—</span>
                  )}
                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: '3px' }}>
                    {bean.dependencies?.map((dep, dIdx) => (
                      <span className="mini-badge" key={dIdx} title={`${dep.name} (${dep.injectionType})`}>{dep.type}</span>
                    ))}
                  </div>
                </td>
                <td style={{ color: 'var(--text-tertiary)' }}>{bean.profiles?.join(', ') || '—'}</td>
              </tr>
            ))}
            {filteredBeans.length === 0 && (
              <tr><td colSpan={5} style={{ color: 'var(--text-tertiary)' }}>No beans match this filter.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </>
  );
};
