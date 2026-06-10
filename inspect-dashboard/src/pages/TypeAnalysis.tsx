import React, { useEffect, useState } from 'react';
import { Card, DatePicker, Row, Col } from 'antd';
import EChart from '../components/EChart';
import { fetchByType, TypeStatItem } from '../api/stats';
import dayjs from 'dayjs';

const { RangePicker } = DatePicker;

const TypeAnalysis: React.FC = () => {
  const [loading, setLoading] = useState(true);
  const [types, setTypes] = useState<TypeStatItem[]>([]);

  const load = (start?: string, end?: string) => {
    setLoading(true);
    fetchByType({ start_date: start, end_date: end })
      .then((r) => setTypes(r.types))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const pieOption = {
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, textStyle: { fontSize: 11 } },
    series: [{
      type: 'pie', radius: ['45%', '70%'], center: ['50%', '45%'],
      data: types.map((t) => ({ name: t.type, value: t.count })),
      label: { formatter: '{b}\n{d}%', fontSize: 10 },
    }],
  };

  const barOption = {
    tooltip: { trigger: 'axis' },
    grid: { left: 100, right: 40, top: 10, bottom: 30 },
    xAxis: { type: 'value' },
    yAxis: { type: 'category', data: types.map((t) => t.type).reverse(), inverse: true },
    series: [{
      type: 'bar',
      data: types.map((t) => ({ value: t.count, itemStyle: { borderRadius: [0, 4, 4, 0] } })).reverse(),
      label: { show: true, position: 'right', fontSize: 10 },
    }],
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
      <Row gutter={16}>
        <Col xs={24} lg={12}>
          <Card title="巡检类型分布">
            <EChart option={pieOption} height={400} loading={loading} />
          </Card>
        </Col>
        <Col xs={24} lg={12}>
          <Card title="巡检类型排名">
            <EChart option={barOption} height={Math.max(400, types.length * 28)} loading={loading} />
          </Card>
        </Col>
      </Row>
    </div>
  );
};

export default TypeAnalysis;
