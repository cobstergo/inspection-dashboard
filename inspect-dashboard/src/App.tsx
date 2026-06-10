import React, { useState } from 'react';
import { Layout, Menu, Typography } from 'antd';
import {
  DashboardOutlined, UserOutlined, AppstoreOutlined,
  TeamOutlined, CloudServerOutlined, SearchOutlined,
} from '@ant-design/icons';
import Overview from './pages/Overview';
import UserAnalysis from './pages/UserAnalysis';
import TypeAnalysis from './pages/TypeAnalysis';
import OrgAnalysis from './pages/OrgAnalysis';
import OmrpAnalysis from './pages/OmrpAnalysis';
import DetailQuery from './pages/DetailQuery';

const { Header, Content } = Layout;

type TabKey = 'overview' | 'users' | 'types' | 'org' | 'omrp' | 'detail';

const TAB_MAP: Record<TabKey, { label: string; icon: React.ReactNode; component: React.ReactNode }> = {
  overview: { label: '概览总览', icon: <DashboardOutlined />, component: <Overview /> },
  users:    { label: '用户分析', icon: <UserOutlined />, component: <UserAnalysis /> },
  types:    { label: '类型分析', icon: <AppstoreOutlined />, component: <TypeAnalysis /> },
  org:      { label: '组织分析', icon: <TeamOutlined />, component: <OrgAnalysis /> },
  omrp:     { label: 'OMRP分析', icon: <CloudServerOutlined />, component: <OmrpAnalysis /> },
  detail:   { label: '明细查询', icon: <SearchOutlined />, component: <DetailQuery /> },
};

const App: React.FC = () => {
  const [activeTab, setActiveTab] = useState<TabKey>('overview');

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
          items={Object.entries(TAB_MAP).map(([key, { label, icon }]) => ({
            key,
            label,
            icon,
          }))}
          style={{ flex: 1, minWidth: 0 }}
        />
      </Header>
      <Content style={{ padding: 24, maxWidth: 1400, margin: '0 auto', width: '100%' }}>
        {TAB_MAP[activeTab].component}
      </Content>
    </Layout>
  );
};

export default App;
