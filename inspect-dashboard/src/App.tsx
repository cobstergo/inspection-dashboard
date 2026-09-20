import React, { useState } from 'react';
import { Layout, Menu, Typography } from 'antd';
import {
  BarChartOutlined, LineChartOutlined, TableOutlined, ClockCircleOutlined,
} from '@ant-design/icons';
import InspectStats from './pages/InspectStats';
import OpsCompare from './pages/OpsCompare';
import ItemInfo from './pages/ItemInfo';
import RecentUpdates from './pages/RecentUpdates';

const { Header, Content } = Layout;

/** 4 个页签，对应 docs/巡检统计运营看板设计文档.md 第 3 章 */
type TabKey = 'stats' | 'ops' | 'items' | 'recent';

const TABS: { key: TabKey; label: string; icon: React.ReactNode }[] = [
  { key: 'stats', label: '巡检项统计', icon: <BarChartOutlined /> },
  { key: 'ops', label: '运营对比分析', icon: <LineChartOutlined /> },
  { key: 'items', label: '巡检项基本信息', icon: <TableOutlined /> },
  { key: 'recent', label: '最新更新的巡检项', icon: <ClockCircleOutlined /> },
];

const App: React.FC = () => {
  const [activeTab, setActiveTab] = useState<TabKey>('stats');

  const renderActiveTab = () => {
    switch (activeTab) {
      case 'ops':
        return <OpsCompare />;
      case 'items':
        return <ItemInfo />;
      case 'recent':
        return <RecentUpdates />;
      case 'stats':
      default:
        return <InspectStats />;
    }
  };

  return (
    <Layout style={{ minHeight: '100vh', background: '#f0f2f5' }}>
      <Header style={{
        background: '#001529', display: 'flex', alignItems: 'center',
        padding: '0 24px', position: 'sticky', top: 0, zIndex: 100,
      }}>
        <Typography.Title level={4} style={{ color: '#fff', margin: '0 24px 0 0', whiteSpace: 'nowrap' }}>
          巡检项统计运营平台
        </Typography.Title>
        <Menu
          theme="dark"
          mode="horizontal"
          selectedKeys={[activeTab]}
          onClick={({ key }) => setActiveTab(key as TabKey)}
          items={TABS}
          style={{ flex: 1, minWidth: 0 }}
        />
      </Header>
      <Content style={{ padding: 24, maxWidth: 1400, margin: '0 auto', width: '100%' }}>
        {renderActiveTab()}
      </Content>
    </Layout>
  );
};

export default App;
