import React from 'react';
import { Card, Statistic, Spin } from 'antd';
import { ArrowUpOutlined, ArrowDownOutlined } from '@ant-design/icons';

interface KPICardProps {
  title: string;
  value: number | string;
  suffix?: string;
  change?: { value: number; isUp: boolean };
  icon: React.ReactNode;
  color: string;
  loading?: boolean;
}

const KPICard: React.FC<KPICardProps> = ({ title, value, suffix, change, icon, color, loading }) => (
  <Card
    hoverable
    loading={loading}
    style={{ borderRadius: 8, height: '100%' }}
    bodyStyle={{ padding: 20 }}
  >
    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
      <div style={{ flex: 1 }}>
        <div style={{ fontSize: 13, color: '#8c8c8c', marginBottom: 8 }}>{title}</div>
        <Statistic
          value={value}
          suffix={suffix}
          valueStyle={{ fontSize: 28, fontWeight: 700 }}
        />
        {change && (
          <div style={{
            fontSize: 12, marginTop: 4,
            color: change.isUp ? '#52c41a' : '#ff4d4f',
          }}>
            {change.isUp ? <ArrowUpOutlined /> : <ArrowDownOutlined />}
            {' '}{change.isUp ? '↑' : '↓'}{Math.abs(change.value)}%
          </div>
        )}
      </div>
      <div style={{
        width: 44, height: 44, borderRadius: 10,
        display: 'flex', alignItems: 'center', justifyContent: 'center',
        background: color + '18', color, fontSize: 22,
      }}>
        {icon}
      </div>
    </div>
  </Card>
);

export default KPICard;
