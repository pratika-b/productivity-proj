import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import AppLayout from './components/layout/AppLayout';
import DashboardPage   from './pages/DashboardPage';
import GoalsPage       from './pages/GoalsPage';
import TasksPage       from './pages/TasksPage';
import ProductivityPage from './pages/ProductivityPage';
import ProvenancePage from './pages/ProvenancePage';

// ── TanStack Query client ─────────────────────────────────────────────
const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      staleTime: 30_000,       // 30 seconds
      refetchOnWindowFocus: false,
    },
  },
});

// ── App ───────────────────────────────────────────────────────────────

/**
 * Root application component.
 *
 * Routing strategy:
 *  - / → redirects to /dashboard
 *  - All app routes are wrapped in AppLayout (sidebar + topbar)
 *  - Auth routes (/login, /register) will be added in Phase 2
 */
export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <BrowserRouter>
        <Routes>
          {/* Root redirect */}
          <Route index element={<Navigate to="/dashboard" replace />} />

          {/* Authenticated app shell */}
          <Route element={<AppLayout />}>
            <Route path="dashboard"     element={<DashboardPage />} />
            <Route path="goals"         element={<GoalsPage />} />
            <Route path="tasks"         element={<TasksPage />} />
            <Route path="checkins"      element={<PlaceholderPage title="Check-ins" phase="Phase 4" />} />
            <Route path="productivity/me"  element={<ProductivityPage />} />
            <Route path="productivity/provenance" element={<ProvenancePage />} />
            <Route path="productivity/team" element={<PlaceholderPage title="Team Productivity" phase="Phase 4" />} />
            <Route path="benchmarks"    element={<PlaceholderPage title="Benchmarks" phase="Phase 4" />} />
            <Route path="surveys"       element={<PlaceholderPage title="Surveys" phase="Phase 5" />} />
            <Route path="notifications" element={<PlaceholderPage title="Notifications" phase="Phase 5" />} />
            <Route path="reports"       element={<PlaceholderPage title="Reports" phase="Phase 5" />} />
            <Route path="admin/users"   element={<PlaceholderPage title="Users" phase="Phase 2" />} />
            <Route path="admin/departments" element={<PlaceholderPage title="Departments" phase="Phase 2" />} />
            <Route path="admin/score-config" element={<PlaceholderPage title="Score Configuration" phase="Phase 4" />} />
          </Route>

          {/* 404 fallback */}
          <Route path="*" element={<Navigate to="/dashboard" replace />} />
        </Routes>
      </BrowserRouter>
    </QueryClientProvider>
  );
}

// ── Generic placeholder ───────────────────────────────────────────────

function PlaceholderPage({ title, phase }: { title: string; phase: string }) {
  return (
    <div className="flex flex-col items-center justify-center py-24 text-center animate-fade-in">
      <div className="w-16 h-16 rounded-2xl bg-primary-50 flex items-center justify-center mb-4">
        <span className="text-2xl">🚧</span>
      </div>
      <h2 className="text-xl font-semibold text-surface-700">{title}</h2>
      <p className="mt-2 text-sm text-surface-400 max-w-xs">
        This page will be implemented in <strong>{phase}</strong>.
      </p>
    </div>
  );
}
