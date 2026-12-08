import React, { useState, useEffect, useCallback } from 'react';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { Sidebar } from './Sidebar';
import { Header } from './Header';
import { CommandPalette } from '../navigation/CommandPalette';
import { useProjects } from '../../context/ProjectContext';
import { useToast } from '../../context/ToastContext';
import { deploymentsApi } from '../../api/deployments';

export const MainLayout: React.FC = () => {
  const { activeProject } = useProjects();
  const toast = useToast();
  const location = useLocation();
  const navigate = useNavigate();

  const [isCollapsed, setIsCollapsed] = useState(false);
  const [isMobileOpen, setIsMobileOpen] = useState(false);
  const [isCommandPaletteOpen, setIsCommandPaletteOpen] = useState(false);
  const [isHeaderDeploying, setIsHeaderDeploying] = useState(false);

  const handleHeaderDeploy = useCallback(async () => {
    if (!activeProject || isHeaderDeploying) return;
    setIsHeaderDeploying(true);
    try {
      const branch = activeProject.deploymentBranch || 'main';
      const newDeployment = await deploymentsApi.triggerDeployment(activeProject.id, { branch });
      toast.success(`Deployment queued for ${activeProject.name} (${branch})`);
      navigate('/deployments', { state: { triggeredDeployment: newDeployment } });
    } catch {
      toast.error('Failed to trigger deployment. Please ensure a worker is available.');
    } finally {
      setIsHeaderDeploying(false);
    }
  }, [activeProject, isHeaderDeploying, navigate, toast]);

  // Global Ctrl + K listener
  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setIsCommandPaletteOpen((prev) => !prev);
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, []);

  const getPageTitle = (pathname: string) => {
    switch (pathname) {
      case '/':
        return 'Overview & Projects';
      case '/deployments':
        return 'Deployments & Logs';
      case '/containers':
        return 'Containers & Telemetry';
      case '/env-vars':
        return 'Secrets & Env';
      case '/settings':
        return 'Settings & Webhooks';
      default:
        return 'Dashboard';
    }
  };

  return (
    <div className="min-h-screen bg-[#FDF2E9] text-[#1F1614] flex m-0 p-0 font-sans antialiased selection:bg-[#C2410C]/20 selection:text-[#9A3412] relative overflow-x-clip">
      {/* Subtle Warm Ambient Pattern */}
      <div className="fixed inset-0 pointer-events-none overflow-hidden z-0 bg-grid-pattern opacity-40" />
      <div className="fixed inset-0 pointer-events-none overflow-hidden z-0">
        <div className="absolute -top-40 left-1/4 w-[600px] h-[600px] bg-[#FDBA74]/15 rounded-full blur-[140px] opacity-70" />
        <div className="absolute top-1/3 -right-40 w-[500px] h-[500px] bg-[#FB7185]/8 rounded-full blur-[140px] opacity-50" />
      </div>

      {/* Global Command Palette */}
      <CommandPalette
        isOpen={isCommandPaletteOpen}
        onClose={() => setIsCommandPaletteOpen(false)}
      />

      {/* Desktop & Mobile Responsive Sidebar */}
      <Sidebar
        isCollapsed={isCollapsed}
        onToggleCollapse={() => setIsCollapsed(!isCollapsed)}
        isMobileOpen={isMobileOpen}
        onMobileClose={() => setIsMobileOpen(false)}
      />

      {/* Main Content Viewport */}
      <div className="flex-1 flex flex-col min-w-0 transition-all duration-300 relative z-10">
        <Header 
          currentPageTitle={getPageTitle(location.pathname)}
          isSidebarCollapsed={isCollapsed}
          onToggleSidebarCollapse={() => setIsCollapsed(!isCollapsed)}
          onDeployTrigger={handleHeaderDeploy}
          isDeploying={isHeaderDeploying}
          onOpenCommandPalette={() => setIsCommandPaletteOpen(true)}
          onMobileMenuToggle={() => setIsMobileOpen(true)}
        />

        <main className="flex-1 p-4 sm:p-6 lg:p-8 max-w-7xl w-full mx-auto space-y-6">
          <Outlet />
        </main>
      </div>
    </div>
  );
};
