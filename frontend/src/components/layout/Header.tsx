import React, { useState, useEffect } from 'react';
import { Play, Activity, Search, Menu, Command, PanelLeftOpen, PanelLeftClose, ExternalLink } from 'lucide-react';
import { useProjects } from '../../context/ProjectContext';
import { routesApi } from '../../api/routes';
import type { AppRoute } from '../../types/route';
import { Button } from '../ui/Button';

interface HeaderProps {
  currentPageTitle: string;
  isSidebarCollapsed?: boolean;
  onToggleSidebarCollapse?: () => void;
  onDeployTrigger?: () => void;
  isDeploying?: boolean;
  onOpenCommandPalette?: () => void;
  onMobileMenuToggle?: () => void;
}

export const Header: React.FC<HeaderProps> = ({ 
  currentPageTitle,
  isSidebarCollapsed = false,
  onToggleSidebarCollapse,
  onDeployTrigger,
  isDeploying = false,
  onOpenCommandPalette,
  onMobileMenuToggle,
}) => {
  const { activeProject } = useProjects();
  const projectName = activeProject?.name || 'All Projects';
  const [activeRoute, setActiveRoute] = useState<AppRoute | null>(null);

  useEffect(() => {
    let cancelled = false;
    if (!activeProject?.id) {
      setActiveRoute(null);
      return;
    }
    routesApi.getProjectRoute(activeProject.id)
      .then((route) => {
        if (!cancelled) setActiveRoute(route);
      })
      .catch(() => {
        if (!cancelled) setActiveRoute(null);
      });
    return () => {
      cancelled = true;
    };
  }, [activeProject?.id, currentPageTitle]);

  return (
    <header className="border-b border-[#EED9C9] bg-[#FDF2E9]/90 sticky top-0 z-20 px-4 sm:px-6 py-3 flex items-center justify-between backdrop-blur-xl transition-colors">
      {/* Left: Mobile Toggle & Breadcrumbs */}
      <div className="flex items-center gap-3 min-w-0">
        {onMobileMenuToggle && (
          <button
            type="button"
            onClick={onMobileMenuToggle}
            className="lg:hidden p-1.5 rounded-lg border border-[#ECD8C8] bg-white text-[#5C4B46] hover:text-[#1F1614] hover:bg-[#FFF8F2] transition-colors cursor-pointer"
            aria-label="Open navigation menu"
          >
            <Menu className="w-4 h-4" />
          </button>
        )}

        {onToggleSidebarCollapse && (
          <button
            type="button"
            onClick={onToggleSidebarCollapse}
            className="hidden lg:flex p-1.5 rounded-lg border border-[#ECD8C8] bg-white text-[#5C4B46] hover:text-[#1F1614] hover:bg-[#FFF8F2] transition-colors cursor-pointer"
            title={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            aria-label={isSidebarCollapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          >
            {isSidebarCollapsed ? (
              <PanelLeftOpen className="w-4 h-4" />
            ) : (
              <PanelLeftClose className="w-4 h-4" />
            )}
          </button>
        )}

        <div className="flex items-center gap-2 text-xs truncate">
          <span className="text-[#7D6963] font-mono text-[11px] hidden sm:inline">ShipIt</span>
          <span className="text-[#C7B0A2] hidden sm:inline">/</span>
          <span className="font-semibold text-[#1F1614] truncate">{projectName}</span>
          <span className="text-[#C7B0A2]">/</span>
          <span className="text-[#C2410C] font-mono text-[11px] font-semibold truncate">
            {currentPageTitle}
          </span>
        </div>
      </div>

      {/* Center: Command Palette Trigger Button */}
      {onOpenCommandPalette && (
        <button
          type="button"
          onClick={onOpenCommandPalette}
          className="hidden md:flex items-center justify-between gap-3 px-3 py-1.5 rounded-xl border border-[#ECD8C8] bg-white hover:border-[#C2410C]/45 text-xs text-[#7D6963] hover:text-[#1F1614] transition-all cursor-pointer shadow-xs min-w-[220px]"
        >
          <div className="flex items-center gap-2">
            <Search className="w-3.5 h-3.5 text-[#C2410C]" />
            <span className="text-[11px]">Quick actions & search...</span>
          </div>
          <div className="flex items-center gap-0.5 px-1.5 py-0.5 rounded bg-[#FDF2E9] border border-[#ECD8C8] text-[10px] font-mono text-[#7D6963]">
            <Command className="w-2.5 h-2.5 mr-0.5" />
            <span>K</span>
          </div>
        </button>
      )}

      {/* Right: Telemetry & Primary Action */}
      <div className="flex items-center gap-2.5 shrink-0">
        {/* Mobile Search Icon */}
        {onOpenCommandPalette && (
          <button
            type="button"
            onClick={onOpenCommandPalette}
            className="md:hidden p-2 rounded-lg border border-[#ECD8C8] bg-white text-[#5C4B46] hover:text-[#C2410C] hover:bg-[#FFF8F2] transition-colors cursor-pointer"
            title="Open command palette"
          >
            <Search className="w-4 h-4" />
          </button>
        )}

        {/* Port Indicator */}
        {activeRoute?.active && activeRoute.targetPort ? (
          <a
            href={activeRoute.proxyUrl || activeRoute.directUrl}
            target="_blank"
            rel="noreferrer"
            title={`Open live app (${activeRoute.proxyUrl})`}
            className="hidden sm:flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-white border border-[#BBF7D0] hover:border-[#16A34A] text-xs font-mono text-[#15803D] shadow-xs transition-colors"
          >
            <Activity className="w-3 h-3 text-[#16A34A] animate-pulse" />
            <span className="text-[#5C4B46] text-[11px]">Live:</span>
            <span className="font-semibold">:{activeRoute.targetPort}</span>
            <ExternalLink className="w-3 h-3" />
          </a>
        ) : activeProject?.port ? (
          <div
            className="hidden sm:flex items-center gap-1.5 px-2.5 py-1 rounded-lg bg-white border border-[#ECD8C8] text-xs font-mono text-[#5C4B46] shadow-xs"
            title="Configured internal container port (no live deployment active)"
          >
            <span className="w-2 h-2 rounded-full bg-[#B8A39A]" />
            <span className="text-[#7D6963] text-[11px]">App Port:</span>
            <span className="text-[#4E1A35] font-semibold">{activeProject.port}</span>
          </div>
        ) : null}

        {/* Deploy Now Button */}
        <Button
          variant="primary"
          size="sm"
          onClick={onDeployTrigger}
          disabled={!activeProject}
          isLoading={isDeploying}
          leftIcon={!isDeploying ? <Play className="w-3.5 h-3.5 fill-current" /> : undefined}
        >
          <span>{isDeploying ? 'Deploying...' : 'Deploy'}</span>
        </Button>
      </div>
    </header>
  );
};
