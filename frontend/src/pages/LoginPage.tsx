import { useState } from 'react';
import { useNavigate, useLocation } from 'react-router-dom';
import { Eye, EyeOff, Zap, AlertCircle } from 'lucide-react';
import { useAuth } from '../hooks/useAuth';
import { Button, Input } from '../components/ui';
import axios from 'axios';

/**
 * LoginPage — public route, redirects to dashboard after successful login.
 *
 * Features:
 *  - Shows a structured error message from the API on failed login.
 *  - Redirects back to the originally requested URL (via router state).
 *  - Password visibility toggle.
 *  - Loading state while the request is in flight.
 */
export default function LoginPage() {
  const { login } = useAuth();
  const navigate  = useNavigate();
  const location  = useLocation();

  const from = (location.state as { from?: { pathname: string } })?.from?.pathname ?? '/dashboard';

  const [email,        setEmail]       = useState('');
  const [password,     setPassword]    = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error,        setError]        = useState<string | null>(null);
  const [isLoading,    setIsLoading]   = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setIsLoading(true);
    try {
      await login(email, password);
      navigate(from, { replace: true });
    } catch (err: unknown) {
      if (axios.isAxiosError(err)) {
        const msg = err.response?.data?.message as string | undefined;
        setError(msg ?? 'Login failed. Please try again.');
      } else {
        setError('An unexpected error occurred. Please try again.');
      }
    } finally {
      setIsLoading(false);
    }
  };

  const fillCredentials = (email: string) => {
    setEmail(email);
    setPassword('Admin@123');
    setError(null);
  };

  return (
    <div className="min-h-screen bg-gradient-to-br from-surface-900 via-surface-800 to-primary-900 flex items-center justify-center p-4">
      <div className="w-full max-w-md animate-slide-up">

        {/* Brand */}
        <div className="flex flex-col items-center mb-8">
          <div className="w-14 h-14 rounded-2xl bg-primary-600 shadow-lg flex items-center justify-center mb-4">
            <Zap className="h-7 w-7 text-white" />
          </div>
          <h1 className="text-2xl font-bold text-white">Athena</h1>
          <p className="mt-1 text-sm text-surface-400">e-Office Productivity Platform</p>
        </div>

        {/* Card */}
        <div className="bg-white/5 backdrop-blur-xl border border-white/10 rounded-2xl p-8 shadow-2xl">
          <h2 className="text-lg font-semibold text-white mb-6">Sign in to your account</h2>

          {/* Error alert */}
          {error && (
            <div className="flex items-start gap-2.5 p-3 mb-5 rounded-lg bg-danger/10 border border-danger/30 text-danger text-sm animate-fade-in">
              <AlertCircle className="h-4 w-4 mt-0.5 shrink-0" />
              <span>{error}</span>
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4" noValidate>
            {/* Email */}
            <div className="flex flex-col gap-1">
              <label htmlFor="email" className="text-sm font-medium text-surface-300">
                Email address
              </label>
              <input
                id="email"
                type="email"
                autoComplete="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="you@example.gov.in"
                className="
                  h-10 px-3 rounded-lg text-sm
                  bg-white/10 border border-white/20 text-white
                  placeholder:text-surface-500
                  focus:outline-none focus:ring-2 focus:ring-primary-500/50 focus:border-primary-500/50
                  transition-colors duration-150
                "
              />
            </div>

            {/* Password */}
            <div className="flex flex-col gap-1">
              <label htmlFor="password" className="text-sm font-medium text-surface-300">
                Password
              </label>
              <div className="relative">
                <input
                  id="password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  required
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  className="
                    w-full h-10 pl-3 pr-10 rounded-lg text-sm
                    bg-white/10 border border-white/20 text-white
                    placeholder:text-surface-500
                    focus:outline-none focus:ring-2 focus:ring-primary-500/50 focus:border-primary-500/50
                    transition-colors duration-150
                  "
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((v) => !v)}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-surface-400 hover:text-surface-200 transition-colors"
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </div>

            {/* Submit */}
            <Button
              type="submit"
              variant="primary"
              size="lg"
              loading={isLoading}
              className="w-full mt-2"
              disabled={!email || !password}
            >
              Sign in
            </Button>
          </form>
        </div>

        {/* Dev credentials panel */}
        <div className="mt-4 p-4 rounded-xl border border-white/10 bg-white/5 backdrop-blur-sm">
          <p className="text-xs font-semibold text-surface-400 uppercase tracking-wider mb-3">
            Dev credentials — click to fill
          </p>
          <div className="grid grid-cols-2 gap-2">
            {DEV_USERS.map((u) => (
              <button
                key={u.email}
                type="button"
                onClick={() => fillCredentials(u.email)}
                className="flex flex-col items-start px-3 py-2 rounded-lg bg-white/5 border border-white/10 hover:bg-white/10 transition-colors text-left group"
              >
                <span className={`text-[10px] font-semibold px-1.5 py-0.5 rounded mb-1 ${u.badgeClass}`}>
                  {u.role}
                </span>
                <span className="text-xs text-surface-300 truncate w-full">{u.email}</span>
              </button>
            ))}
          </div>
          <p className="mt-2 text-[10px] text-surface-500 text-center">Password: Admin@123</p>
        </div>

      </div>
    </div>
  );
}

// ── Dev user quick-fill ────────────────────────────────────────────────

const DEV_USERS = [
  { email: 'admin@athena.dev',    role: 'ADMIN',           badgeClass: 'bg-danger/20 text-red-300' },
  { email: 'depthead@athena.dev', role: 'DEPT HEAD',       badgeClass: 'bg-warning/20 text-yellow-300' },
  { email: 'teamhead@athena.dev', role: 'TEAM HEAD',       badgeClass: 'bg-info/20 text-blue-300' },
  { email: 'employee@athena.dev', role: 'EMPLOYEE',        badgeClass: 'bg-success/20 text-green-300' },
];
