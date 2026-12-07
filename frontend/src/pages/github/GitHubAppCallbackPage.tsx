import React, { useEffect, useState, useRef } from 'react';
import { useNavigate, useSearchParams, Link } from 'react-router-dom';
import { Rocket, AlertCircle, ArrowLeft, Loader2, CheckCircle2 } from 'lucide-react';
import { githubApi } from '../../api/github';
import { useToast } from '../../context/ToastContext';
import { Button } from '../../components/ui/Button';
import axios from 'axios';

export const GitHubAppCallbackPage: React.FC = () => {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const toast = useToast();

  const [error, setError] = useState<string | null>(null);
  const [statusMessage, setStatusMessage] = useState('Registering GitHub App installation...');
  const [isDone, setIsDone] = useState(false);
  const hasProcessed = useRef(false);

  useEffect(() => {
    if (hasProcessed.current) return;

    const installationIdParam = searchParams.get('installation_id');
    const setupAction = searchParams.get('setup_action') || 'install';
    const state = searchParams.get('state');

    if (setupAction === 'request') {
      hasProcessed.current = true;
      setError('Installation request has been submitted to your organization administrators for approval.');
      return;
    }

    if (!installationIdParam || !state) {
      hasProcessed.current = true;
      setError('Missing GitHub App installation parameters (installation_id or state).');
      return;
    }

    const installationId = Number(installationIdParam);
    if (!Number.isInteger(installationId) || installationId <= 0) {
      hasProcessed.current = true;
      setError('Invalid GitHub App installation ID received.');
      return;
    }

    hasProcessed.current = true;

    const completeInstallation = async () => {
      try {
        setStatusMessage('Validating installation state with ShipIt...');
        const connection = await githubApi.handleInstallationCallback({
          installationId,
          setupAction,
          state,
        });

        setStatusMessage('Verifying repository permissions on GitHub...');
        const verified = await githubApi.verifyConnection(connection.id);

        setIsDone(true);
        const accountLabel = verified.accountLogin ? ` (${verified.accountLogin})` : '';
        setStatusMessage(`GitHub App connected${accountLabel}! Redirecting back to ShipIt...`);
        toast.success(`GitHub App connected${accountLabel}`);

        const returnTo = sessionStorage.getItem('shipit_github_install_return') || '/';
        sessionStorage.removeItem('shipit_github_install_return');

        setTimeout(() => {
          navigate(returnTo, { replace: true });
        }, 700);
      } catch (err: unknown) {
        if (axios.isAxiosError(err)) {
          const apiMsg = err.response?.data?.message || err.response?.data?.error;
          setError(apiMsg || 'Failed to verify GitHub App installation. Please try again.');
        } else {
          setError('An unexpected error occurred while connecting the GitHub App.');
        }
      }
    };

    completeInstallation();
  }, [searchParams, navigate, toast]);

  return (
    <div className="min-h-screen bg-[#FDF2E9] text-[#1F1614] flex flex-col justify-center py-12 sm:px-6 lg:px-8 font-sans antialiased relative overflow-hidden">
      {/* Ambient Lighting Orbs */}
      <div className="fixed inset-0 pointer-events-none overflow-hidden z-0 bg-grid-pattern opacity-40" />
      <div className="fixed inset-0 pointer-events-none overflow-hidden z-0">
        <div className="absolute -top-32 left-1/3 w-[500px] h-[500px] bg-[#FDBA74]/20 rounded-full blur-[140px]" />
        <div className="absolute -bottom-32 right-1/4 w-[500px] h-[500px] bg-[#4E1A35]/8 rounded-full blur-[140px]" />
      </div>

      <div className="sm:mx-auto sm:w-full sm:max-w-md relative z-10">
        <div className="flex items-center justify-center gap-3 mb-2">
          <div className="w-11 h-11 rounded-2xl bg-[#4E1A35] text-white flex items-center justify-center font-bold text-lg shadow-[0_8px_20px_-4px_rgba(78,26,53,0.35)] border border-[#67294A]">
            <Rocket className="w-5 h-5 text-[#FB923C]" />
          </div>
          <span className="font-bold tracking-tight text-2xl text-[#1F1614] font-mono">ShipIt</span>
        </div>
        <h2 className="text-center text-xs text-[#7D6963] font-mono tracking-wide">
          GITHUB APP INSTALLATION CALLBACK
        </h2>
      </div>

      <div className="mt-8 sm:mx-auto sm:w-full sm:max-w-md px-4 sm:px-0 relative z-10">
        <div className="bg-white border border-[#ECD8C8] py-8 px-6 shadow-[0_16px_40px_-12px_rgba(78,26,53,0.12)] rounded-2xl sm:px-10 space-y-6 text-center relative overflow-hidden">
          <div className="absolute top-0 left-0 right-0 h-[3px] bg-gradient-to-r from-[#4E1A35] via-[#C2410C] to-[#4E1A35]" />

          {error ? (
            <div className="space-y-5">
              <div className="p-3.5 rounded-xl bg-[#FEE2E2] border border-[#FECACA] text-[#B91C1C] text-xs flex items-start gap-2.5 text-left">
                <AlertCircle className="w-4 h-4 text-[#DC2626] shrink-0 mt-0.5" />
                <span>{error}</span>
              </div>

              <Link to="/settings" className="block">
                <Button variant="secondary" size="md" className="w-full" leftIcon={<ArrowLeft className="w-4 h-4" />}>
                  Return to Settings
                </Button>
              </Link>
            </div>
          ) : (
            <div className="flex flex-col items-center justify-center py-4 space-y-4">
              {isDone ? (
                <CheckCircle2 className="w-8 h-8 text-[#16A34A]" />
              ) : (
                <Loader2 className="w-8 h-8 animate-spin text-[#C2410C]" />
              )}
              <p className="text-xs font-medium text-[#433633] font-mono">{statusMessage}</p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
