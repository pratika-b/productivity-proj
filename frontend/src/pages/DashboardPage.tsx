import { LayoutDashboard, TrendingUp, Target, CheckSquare, Users } from 'lucide-react';
import Card from '../components/ui/Card';

/**
 * DashboardPage — placeholder.
 * Real content (role-based widgets, charts) implemented in Phase 5.
 */
export default function DashboardPage() {
  const stats = [
    { label: 'Active Goals',    value: '—', icon: <Target className="h-5 w-5" />,      color: 'text-primary-600 bg-primary-50' },
    { label: 'Tasks Due Today', value: '—', icon: <CheckSquare className="h-5 w-5" />, color: 'text-warning bg-warning-light' },
    { label: 'Productivity',    value: '—', icon: <TrendingUp className="h-5 w-5" />,  color: 'text-success bg-success-light' },
    { label: 'Team Members',    value: '—', icon: <Users className="h-5 w-5" />,        color: 'text-info bg-info-light' },
  ];

  return (
    <div className="space-y-6 animate-fade-in">
      {/* Page header */}
      <div className="page-header">
        <div>
          <h1 className="flex items-center gap-2">
            <LayoutDashboard className="h-6 w-6 text-primary-600" />
            Dashboard
          </h1>
          <p className="mt-1 text-sm text-surface-400">
            Overview of your goals, tasks, and productivity.
          </p>
        </div>
      </div>

      {/* Stat cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        {stats.map((s) => (
          <Card key={s.label} padding="md">
            <div className="flex items-center gap-4">
              <span className={`p-2.5 rounded-xl ${s.color}`}>{s.icon}</span>
              <div>
                <p className="text-2xl font-bold text-surface-900">{s.value}</p>
                <p className="text-xs text-surface-400 mt-0.5">{s.label}</p>
              </div>
            </div>
          </Card>
        ))}
      </div>

      {/* Placeholder content notice */}
      <Card padding="none">
        <Card.Header>
          <h3 className="text-base font-semibold text-surface-700">Coming in Phase 5</h3>
        </Card.Header>
        <Card.Body>
          <p className="text-sm text-surface-400">
            Role-based dashboard widgets, charts, and quick actions will be implemented
            in <strong>Phase 5 — Engagement & Analytics</strong>.
          </p>
        </Card.Body>
      </Card>
    </div>
  );
}
