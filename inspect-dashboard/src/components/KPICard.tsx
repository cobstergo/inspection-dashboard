import React from 'react';
import { Card, Statistic } from 'antd';
import { ArrowUpOutlined, ArrowDownOutlined } from '@ant-design/icons';

export interface KPICardProps {
  title: string;
  value: number | string;
  suffix?: string;
  /** 环比 */
  change?: { value: number; isUp: boolean };
  /** 副指标，如「均 1,855 行/项」；用于承载双数字卡片 */
  sub?: React.ReactNode;
  icon?: React.ReactNode;
  color: string;
  loading?: boolean;
}

const KPICard: React.FC<KPICardProps> = ({
  title, value, suffix, change, sub, icon, color, loading,
}) => (
  <Card
    hoverable
    loading={loading}
    style={{ borderRadius: 8, height: '100%' }}
    styles={{ body: { padding: 20 } }}
  >
    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
      <div style={{ flex: 1, minWidth: 0 }}>
        <div style={{ fontSize: 13, color: '#8c8c8c', marginBottom: 8 }}>{title}</div>
        <Statistic
          value={value}
          suffix={suffix}
          valueStyle={{ fontSize: 28, fontWeight: 700 }}
        />
        {sub && (
          <div style={{ fontSize: 12, color: '#8c8c8c', marginTop: 4 }}>{sub}</div>
        )}
        {change && (
          <div style={{
            fontSize: 12, marginTop: 4,
            color: change.isUp ? '#52c41a' : '#ff4d4f',
          }}>
            {change.isUp ? <ArrowUpOutlined /> : <ArrowDownOutlined />}
            {' '}{Math.abs(change.value)}%
          </div>
        )}
      </div>
      {icon && (
        <div style={{
          width: 44, height: 44, borderRadius: 10, flexShrink: 0,
          display: 'flex', alignItems: 'center', justifyContent: 'center',
          background: color + '18', color, fontSize: 22,
        }}>
          {icon}
        </div>
      )}
    </div>
  </Card>
);

export default KPICard;
