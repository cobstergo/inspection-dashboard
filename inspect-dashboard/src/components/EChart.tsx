import React, { useRef, useEffect } from 'react';
import * as echarts from 'echarts';
import { Spin } from 'antd';

interface EChartProps {
  option: echarts.EChartsOption;
  height?: number | string;
  loading?: boolean;
  style?: React.CSSProperties;
}

const EChart: React.FC<EChartProps> = ({ option, height = 300, loading, style }) => {
  const ref = useRef<HTMLDivElement>(null);
  const instance = useRef<echarts.ECharts>();

  useEffect(() => {
    if (!ref.current) return;
    if (!instance.current) {
      instance.current = echarts.init(ref.current);
    }
    instance.current.setOption(option, true);
  }, [option]);

  useEffect(() => {
    const handleResize = () => instance.current?.resize();
    window.addEventListener('resize', handleResize);
    return () => {
      window.removeEventListener('resize', handleResize);
      instance.current?.dispose();
    };
  }, []);

  if (loading) {
    return <div style={{ height, display: 'flex', alignItems: 'center', justifyContent: 'center' }}><Spin /></div>;
  }

  return <div ref={ref} style={{ height, width: '100%', ...style }} />;
};

export default EChart;
