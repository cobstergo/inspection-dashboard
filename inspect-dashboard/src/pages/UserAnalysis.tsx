import React, { useEffect, useState } from 'react';
import { Card, DatePicker } from 'antd';
import EChart from '../components/EChart';
import { fetchByUser, UserRankItem, defaultDateRange } from '../api/stats';
import dayjs from 'dayjs';

const { RangePicker } = DatePicker;

const UserAnalysis: React.FC = () => {
  const [loading, setLoading] = useState(true);
  const [users, setUsers] = useState<UserRankItem[]>([]);
  const [dates, setDates] = useState(defaultDateRange());

  useEffect(() => {
    setLoading(true);
    fetchByUser({ start_date: dates.start_date, end_date: dates.end_date, top_n: 20 })
      .then((r) => setUsers(r.ranking))
      .finally(() => setLoading(false));
  }, [dates]);

  const option = {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 120, right: 60, top: 20, bottom: 30 },
    xAxis: { type: 'value', name: '生成量' },
    yAxis: {
      type: 'category',
      data: users.map((u) => `${u.user_name || u.user_id} (${u.team || '-'})`).reverse(),
      axisLabel: { fontSize: 11 },
      inverse: true,
    },
    series: [{
      type: 'bar',
      data: users.map((u) => ({
        value: u.count,
        itemStyle: {
          color: u.rank <= 3 ? '#faad14' : '#3b82f6',
          borderRadius: [0, 4, 4, 0],
        },
      })).reverse(),
      label: { show: true, position: 'right', fontSize: 11 },
    }],
  };

  return (
    <div>
      <div style={{ marginBottom: 20, display: 'flex', justifyContent: 'flex-end' }}>
        <RangePicker
          defaultValue={[dayjs().subtract(30, 'day'), dayjs()]}
          onChange={(d) => {
            if (d?.[0] && d?.[1]) setDates({ start_date: d[0].format('YYYY-MM-DD'), end_date: d[1].format('YYYY-MM-DD') });
          }}
        />
      </div>
      <Card title="用户贡献排名 TOP20">
        <EChart option={option} height={Math.max(400, users.length * 30)} loading={loading} />
      </Card>
    </div>
  );
};

export default UserAnalysis;
