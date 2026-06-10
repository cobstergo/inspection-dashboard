import React, { useEffect, useState } from 'react';
import { Card, DatePicker, Row, Col, Tabs } from 'antd';
import EChart from '../components/EChart';
import { fetchByDepartment, fetchByPdu, fetchByTeam, fetchByResponsibility, OrgStatItem } from '../api/stats';
import dayjs from 'dayjs';

const { RangePicker } = DatePicker;

const BarPanel: React.FC<{ data: OrgStatItem[]; loading: boolean; title: string }> = ({ data, loading, title }) => {
  const option = {
    tooltip: { trigger: 'axis' },
    grid: { left: 140, right: 60, top: 10, bottom: 30 },
    xAxis: { type: 'value', name: '生成量' },
    yAxis: { type: 'category', data: data.map((d) => d.name).reverse(), inverse: true },
    series: [{
      type: 'bar',
      data: data.map((d) => ({ value: d.generation_count, itemStyle: { borderRadius: [0, 4, 4, 0] } })).reverse(),
      label: { show: true, position: 'right', fontSize: 10 },
    }],
  };

  return (
    <Card title={title}>
      <EChart option={option} height={Math.max(350, data.length * 30)} loading={loading} />
    </Card>
  );
};

const OrgAnalysis: React.FC = () => {
  const [loading, setLoading] = useState(true);
  const [departments, setDepartments] = useState<OrgStatItem[]>([]);
  const [pdus, setPdus] = useState<OrgStatItem[]>([]);
  const [teams, setTeams] = useState<OrgStatItem[]>([]);
  const [responsibilities, setResponsibilities] = useState<OrgStatItem[]>([]);
  const [tab, setTab] = useState('department');

  const load = async (start?: string, end?: string) => {
    setLoading(true);
    const p = { start_date: start, end_date: end };
    try {
      const [d, pdu, t, r] = await Promise.all([
        fetchByDepartment(p), fetchByPdu(p), fetchByTeam(p), fetchByResponsibility(p),
      ]);
      setDepartments(d); setPdus(pdu); setTeams(t); setResponsibilities(r);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, []);

  const panels: Record<string, { title: string; data: OrgStatItem[] }> = {
    department: { title: '部门统计', data: departments },
    pdu: { title: 'PDU 统计', data: pdus },
    team: { title: '团队统计', data: teams },
    responsibility: { title: '责任田统计', data: responsibilities },
  };

  return (
    <div>
      <div style={{ marginBottom: 20, display: 'flex', justifyContent: 'flex-end' }}>
        <RangePicker
          defaultValue={[dayjs().subtract(30, 'day'), dayjs()]}
          onChange={(d) => {
            if (d?.[0] && d?.[1]) load(d[0].format('YYYY-MM-DD'), d[1].format('YYYY-MM-DD'));
          }}
        />
      </div>
      <Tabs
        activeKey={tab}
        onChange={setTab}
        items={Object.entries(panels).map(([key, { title, data }]) => ({
          key, label: title,
          children: <BarPanel data={data} loading={loading} title={title} />,
        }))}
      />
    </div>
  );
};

export default OrgAnalysis;
