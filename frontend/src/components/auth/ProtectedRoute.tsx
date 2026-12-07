import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { Rocket } from 'lucide-react';

interface ProtectedRouteProps {
  children: React.ReactNode;
}

export const ProtectedRoute: React.FC<ProtectedRouteProps> = ({ children }) => {
  const { isAuthenticated, isLoading } = useAuth();
  const location = useLocation();

  if (isLoading) {
    return (
      <div className="min-h-screen bg-[#FDF2E9] flex flex-col items-center justify-center space-y-4 font-sans select-none relative overflow-hidden">
        <div className="w-12 h-12 rounded-2xl bg-[#C2410C] text-white flex items-center justify-center shadow-[0_6px_20px_-3px_rgba(194,65,12,0.45)] border border-[#EA580C]/40 animate-pulse">
          <Rocket className="w-6 h-6 text-white" />
        </div>
        <div className="flex flex-col items-center space-y-1">
          <span className="text-sm font-bold tracking-tight text-[#1F1614] font-mono">ShipIt PaaS</span>
          <span className="text-xs text-[#7D6963] font-mono">Authenticating session...</span>
        </div>
      </div>
    );
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  return <>{children}</>;
};
