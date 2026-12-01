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
    <div className="min-h-screen bg-[#080B14] text-slate-100 flex flex-col justify-center py-12 sm:px-6 lg:px-8 font-sans antialiased relative overflow-hidden">
      {/* Ambient Lighting Orbs */}
      <div className="fixed inset-0 pointer-events-none overflow-hidden z-0 bg-grid-pattern opacity-30" />
      <div className="fixed inset-0 pointer-events-none overflow-hidden z-0">
        <div className="absolute -top-32 left-1/3 w-[500px] h-[500px] bg-purple-600/10 rounded-full blur-[140px]" />
        <div className="absolute -bottom-32 right-1/4 w-[500px] h-[500px] bg-blue-600/10 rounded-full blur-[140px]" />
      </div>

      <div className="sm:mx-auto sm:w-full sm:max-w-md relative z-10">
        <div className="flex items-center justify-center gap-3 mb-2">
          <div className="w-11 h-11 rounded-2xl bg-gradient-to-tr from-purple-700 via-purple-600 to-indigo-500 text-white flex items-center justify-center font-bold text-lg shadow-[0_0_24px_-3px_rgba(139,92,246,0.6)] border border-purple-400/30">
            <Rocket className="w-5 h-5 text-purple-100" />
          </div>
          <span className="font-bold tracking-tight text-2xl text-white font-mono">ShipIt</span>
        </div>
        <h2 className="text-center text-xs text-slate-400 font-mono tracking-wide">
          GITHUB APP INSTALLATION CALLBACK
        </h2>
      </div>

      <div className="mt-8 sm:mx-auto sm:w-full sm:max-w-md px-4 sm:px-0 relative z-10">
        <div className="bg-[#111629] border border-[#252D46] py-8 px-6 shadow-2xl rounded-2xl sm:px-10 space-y-6 text-center backdrop-blur-xl relative overflow-hidden">
          <div className="absolute top-0 left-0 right-0 h-[2px] bg-gradient-to-r from-transparent via-[#8B5CF6] to-transparent" />

          {error ? (
            <div className="space-y-5">
              <div className="p-3.5 rounded-xl bg-rose-950/40 border border-rose-800/80 text-rose-300 text-xs flex items-start gap-2.5 text-left">
                <AlertCircle className="w-4 h-4 text-rose-400 shrink-0 mt-0.5" />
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
                <CheckCircle2 className="w-8 h-8 text-emerald-400" />
              ) : (
                <Loader2 className="w-8 h-8 animate-spin text-[#A78BFA]" />
              )}
              <p className="text-xs font-medium text-slate-300 font-mono">{statusMessage}</p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
