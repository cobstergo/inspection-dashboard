import React, { useEffect, useState } from 'react';
import { Card, DatePicker, Row, Col } from 'antd';
import EChart from '../components/EChart';
import { fetchByOmrp, OmrpStatItem } from '../api/stats';
import dayjs from 'dayjs';

const { RangePicker } = DatePicker;

const OmrpAnalysis: React.FC = () => {
  const [loading, setLoading] = useState(true);
  const [omrpData, setOmrpData] = useState<OmrpStatItem[]>([]);

  const load = (start?: string, end?: string) => {
    setLoading(true);
    fetchByOmrp({ start_date: start, end_date: end, top_n: 20 })
      .then((r) => setOmrpData(r.omrp_stats))
      .finally(() => setLoading(false));
  };

  useEffect(() => { load(); }, []);

  const barOption = {
    tooltip: { trigger: 'axis' },
    grid: { left: 180, right: 60, top: 10, bottom: 30 },
    xAxis: { type: 'value', name: '生成量' },
    yAxis: {
      type: 'category',
      data: omrpData.map((o) => {
        const url = o.omrp_address.replace('http://', '').replace('https://', '');
        return url.length > 30 ? url.slice(0, 30) + '...' : url;
      }).reverse(),
      inverse: true,
      axisLabel: { fontSize: 10 },
    },
    series: [{
      type: 'bar',
      data: omrpData.map((o) => ({
        value: o.generation_count,
        itemStyle: { borderRadius: [0, 4, 4, 0] },
      })).reverse(),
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
        <Col span={24}>
          <Card title="OMRP 实例生成量排名">
            <EChart option={barOption} height={Math.max(400, omrpData.length * 30)} loading={loading} />
          </Card>
        </Col>
      </Row>
    </div>
  );
};

export default OmrpAnalysis;
