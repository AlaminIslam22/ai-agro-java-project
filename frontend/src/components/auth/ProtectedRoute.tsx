import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth, type PerspectiveMode } from '../../context/AuthContext';
import { AgricultureLoader } from '../common/AgricultureLoader';

interface ProtectedRouteProps {
  children: React.ReactElement;
  requiredRole?: PerspectiveMode;
}

export const ProtectedRoute: React.FC<ProtectedRouteProps> = ({ children, requiredRole }) => {
  const { isAuthenticated, loading, userRole } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <AgricultureLoader
        mode="fullPage"
        message="Loading your farm workspace..."
        submessage="Checking authentication and permissions"
      />
    );
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  if (requiredRole && userRole !== requiredRole) {
    const fallbackPath = userRole === 'farmer' ? '/farmer/dashboard' : '/dashboard';
    return <Navigate to={fallbackPath} replace />;
  }

  return children;
};
