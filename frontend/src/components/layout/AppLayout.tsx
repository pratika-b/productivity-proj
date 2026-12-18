import { NavLink, Outlet } from 'react-router-dom';
import { clsx } from 'clsx';
import {
  LayoutDashboard,
  Target,
  CheckSquare,
  TrendingUp,
  BarChart3,
  ClipboardList,
  Bell,
  Users,
  Building2,
  Settings,
  ChevronRight,
  GitCommitVertical,
  Zap,
} from 'lucide-react';

// ── Navigation structure ──────────────────────────────────────────────

interface NavItem {
  label:    string;
  to:       string;
  icon:     React.ReactNode;
  end?:     boolean;
}

interface NavGroup {
  groupLabel?: string;
  items:       NavItem[];
}

const NAV_GROUPS: NavGroup[] = [
  {
    items: [
      { label: 'Dashboard',      to: '/dashboard',         icon: <LayoutDashboard className="h-4 w-4" />, end: true },
    ],
  },
  {
    groupLabel: 'OKR',
    items: [
      { label: 'Goals',          to: '/goals',             icon: <Target className="h-4 w-4" /> },
      { label: 'Tasks',          to: '/tasks',             icon: <CheckSquare className="h-4 w-4" /> },
      { label: 'Check-ins',      to: '/checkins',          icon: <ClipboardList className="h-4 w-4" /> },
    ],
  },
  {
    groupLabel: 'Performance',
    items: [
      { label: 'My Productivity', to: '/productivity/me',  icon: <TrendingUp className="h-4 w-4" /> },
      { label: 'Score provenance', to: '/productivity/provenance', icon: <GitCommitVertical className="h-4 w-4" /> },
      { label: 'Benchmarks',      to: '/benchmarks',       icon: <BarChart3 className="h-4 w-4" /> },
    ],
  },
  {
    groupLabel: 'Engagement',
    items: [
      { label: 'Surveys',         to: '/surveys',          icon: <ClipboardList className="h-4 w-4" /> },
      { label: 'Notifications',   to: '/notifications',    icon: <Bell className="h-4 w-4" /> },
      { label: 'Reports',         to: '/reports',          icon: <BarChart3 className="h-4 w-4" /> },
    ],
  },
  {
    groupLabel: 'Admin',
    items: [
      { label: 'Users',           to: '/admin/users',      icon: <Users className="h-4 w-4" /> },
      { label: 'Departments',     to: '/admin/departments',icon: <Building2 className="h-4 w-4" /> },
      { label: 'Score Config',    to: '/admin/score-config',icon: <Settings className="h-4 w-4" /> },
    ],
  },
];

// ── Sidebar ───────────────────────────────────────────────────────────

function Sidebar() {
  return (
    <aside className="flex flex-col h-full w-60 bg-white border-r border-surface-200 shrink-0">
      {/* Logo */}
      <div className="flex items-center gap-2.5 px-5 h-16 border-b border-surface-100 shrink-0">
        <div className="flex items-center justify-center w-8 h-8 rounded-lg bg-primary-600">
          <Zap className="h-4 w-4 text-white" />
        </div>
        <div>
          <p className="text-sm font-bold text-surface-900 leading-tight">Athena</p>
          <p className="text-[10px] text-surface-400 leading-tight">e-Office Platform</p>
        </div>
      </div>

      {/* Navigation */}
      <nav className="flex-1 overflow-y-auto px-3 py-4 space-y-5">
        {NAV_GROUPS.map((group, gi) => (
          <div key={gi}>
            {group.groupLabel && (
              <p className="px-3 mb-1.5 text-[10px] font-semibold text-surface-400 uppercase tracking-widest">
                {group.groupLabel}
              </p>
            )}
            <ul className="space-y-0.5">
              {group.items.map((item) => (
                <li key={item.to}>
                  <NavLink
                    to={item.to}
                    end={item.end}
                    className={({ isActive }) =>
                      clsx(
                        'flex items-center gap-3 px-3 py-2 rounded-lg text-sm font-medium',
                        'transition-colors duration-150',
                        isActive
                          ? 'bg-primary-50 text-primary-700'
                          : 'text-surface-600 hover:bg-surface-100 hover:text-surface-900',
                      )
                    }
                  >
                    <span className="shrink-0">{item.icon}</span>
                    <span className="flex-1">{item.label}</span>
                  </NavLink>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </nav>

      {/* User avatar stub (Phase 2 will populate) */}
      <div className="px-4 py-4 border-t border-surface-100">
        <div className="flex items-center gap-3 p-2 rounded-lg hover:bg-surface-50 cursor-pointer group">
          <div className="w-8 h-8 rounded-full bg-primary-100 flex items-center justify-center text-sm font-semibold text-primary-700 shrink-0">
            U
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-xs font-medium text-surface-800 truncate">User Name</p>
            <p className="text-[10px] text-surface-400 truncate">EMPLOYEE</p>
          </div>
          <ChevronRight className="h-3.5 w-3.5 text-surface-300 group-hover:text-surface-500 shrink-0" />
        </div>
      </div>
    </aside>
  );
}

// ── Top bar ───────────────────────────────────────────────────────────

function TopBar() {
  return (
    <header className="flex items-center justify-between h-16 px-6 bg-white border-b border-surface-200 shrink-0">
      {/* Breadcrumb placeholder — populated by individual pages */}
      <div className="flex items-center gap-2 text-sm text-surface-400">
        <span>Athena</span>
        <ChevronRight className="h-3.5 w-3.5" />
        <span className="text-surface-700 font-medium">Dashboard</span>
      </div>

      {/* Right side */}
      <div className="flex items-center gap-3">
        <button className="relative p-2 rounded-lg text-surface-500 hover:bg-surface-100 transition-colors">
          <Bell className="h-4.5 w-4.5" />
          {/* Unread badge — Phase 5 */}
          <span className="absolute top-1.5 right-1.5 w-2 h-2 bg-danger rounded-full" />
        </button>
      </div>
    </header>
  );
}

// ── AppLayout (root) ──────────────────────────────────────────────────

/**
 * Main application shell: fixed sidebar + scrollable content area.
 * Wrap all authenticated routes with this layout.
 */
export default function AppLayout() {
  return (
    <div className="flex h-screen overflow-hidden bg-surface-50">
      <Sidebar />

      <div className="flex flex-col flex-1 overflow-hidden">
        <TopBar />

        {/* Page content */}
        <main className="flex-1 overflow-y-auto">
          <div className="max-w-screen-xl mx-auto px-6 py-6">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  );
}
