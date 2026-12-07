import React, { useState } from 'react';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import { Rocket, Lock, Mail, AlertCircle, ArrowRight } from 'lucide-react';
import { GoogleOAuthButton } from '../../components/auth/GoogleOAuthButton';
import { Button } from '../../components/ui/Button';
import { Input } from '../../components/ui/Input';
import axios from 'axios';

export const LoginPage: React.FC = () => {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const from = (location.state as { from?: { pathname: string } })?.from?.pathname || '/';

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setIsSubmitting(true);

    try {
      await login({ email, password });
      navigate(from, { replace: true });
    } catch (err: unknown) {
      if (axios.isAxiosError(err)) {
        const msg = err.response?.data?.message || err.response?.data?.error || 'Invalid credentials. Please try again.';
        setError(msg);
      } else {
        setError('An unexpected error occurred. Please try again.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#FDF2E9] text-[#1F1614] flex flex-col justify-center py-12 sm:px-6 lg:px-8 font-sans antialiased relative overflow-hidden">
      {/* Subtle Warm Ambient Orbs */}
      <div className="fixed inset-0 pointer-events-none overflow-hidden z-0 bg-grid-pattern opacity-40" />
      <div className="fixed inset-0 pointer-events-none overflow-hidden z-0">
        <div className="absolute -top-32 left-1/3 w-[500px] h-[500px] bg-[#FDBA74]/20 rounded-full blur-[140px]" />
        <div className="absolute -bottom-32 right-1/4 w-[500px] h-[500px] bg-[#4E1A35]/8 rounded-full blur-[140px]" />
      </div>

      <div className="sm:mx-auto sm:w-full sm:max-w-md relative z-10">
        {/* Brand Header */}
        <div className="flex items-center justify-center gap-3 mb-2">
          <div className="w-11 h-11 rounded-2xl bg-[#4E1A35] text-white flex items-center justify-center font-bold text-lg shadow-[0_8px_20px_-4px_rgba(78,26,53,0.35)] border border-[#67294A]">
            <Rocket className="w-5 h-5 text-[#FB923C]" />
          </div>
          <span className="font-bold tracking-tight text-2xl text-[#1F1614] font-mono">ShipIt</span>
        </div>
        <h2 className="text-center text-xs text-[#7D6963] font-mono tracking-wide">
          DEVELOPER DEPLOYMENT PLATFORM
        </h2>
      </div>

      <div className="mt-8 sm:mx-auto sm:w-full sm:max-w-md px-4 sm:px-0 relative z-10">
        <div className="bg-white border border-[#ECD8C8] py-8 px-6 shadow-[0_16px_40px_-12px_rgba(78,26,53,0.12)] rounded-2xl sm:px-10 space-y-6 relative overflow-hidden">
          <div className="absolute top-0 left-0 right-0 h-[3px] bg-gradient-to-r from-[#4E1A35] via-[#C2410C] to-[#4E1A35]" />
          
          {error && (
            <div className="p-3.5 rounded-xl bg-[#FEE2E2] border border-[#FECACA] text-[#B91C1C] text-xs flex items-center gap-2">
              <AlertCircle className="w-4 h-4 shrink-0" />
              <span>{error}</span>
            </div>
          )}

          {/* OAuth Providers */}
          <div className="space-y-4">
            <div className="space-y-2.5">
              <GoogleOAuthButton onError={(err) => setError(err)} />
            </div>

            <div className="relative flex items-center justify-center">
              <div className="border-t border-[#F3E3D6] w-full" />
              <span className="bg-white px-3 text-[10px] font-medium uppercase tracking-wider text-[#7D6963] font-mono shrink-0">
                Or continue with email
              </span>
              <div className="border-t border-[#F3E3D6] w-full" />
            </div>
          </div>

          <form onSubmit={handleSubmit} className="space-y-4 text-xs">
            <div>
              <label className="block text-[#433633] font-medium mb-1.5">
                Email Address
              </label>
              <Input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="developer@example.com"
                leftIcon={<Mail className="w-4 h-4 text-[#7D6963]" />}
              />
            </div>

            <div>
              <div className="flex items-center justify-between mb-1.5">
                <label className="block text-[#433633] font-medium">
                  Password
                </label>
              </div>
              <Input
                type="password"
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••••••"
                leftIcon={<Lock className="w-4 h-4 text-[#7D6963]" />}
              />
            </div>

            <div className="pt-2">
              <Button
                type="submit"
                isLoading={isSubmitting}
                variant="primary"
                size="md"
                fullWidth={true}
                rightIcon={<ArrowRight className="w-4 h-4" />}
              >
                Sign In
              </Button>
            </div>
          </form>

          <div className="pt-3 text-center text-xs text-[#7D6963] border-t border-[#F3E3D6]">
            Don&apos;t have an account?{' '}
            <Link
              to="/register"
              className="text-[#C2410C] hover:text-[#9A3412] font-semibold hover:underline transition-colors"
            >
              Sign up
            </Link>
          </div>
        </div>
      </div>
    </div>
  );
};
