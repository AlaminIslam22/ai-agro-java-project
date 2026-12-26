import { AgricultureLoader } from './AgricultureLoader';

export const PageSkeletonLoader = () => {
  return (
    <AgricultureLoader
      mode="fullPage"
      message="Loading AgroAI workspace..."
      submessage="Preparing your farm and field tools"
    />
  );
};
