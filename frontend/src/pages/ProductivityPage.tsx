import { TrendingUp } from 'lucide-react';
import Card from '../components/ui/Card';

export default function ProductivityPage() {
  return (
    <div className="space-y-6 animate-fade-in">
      <div className="page-header">
        <div>
          <h1 className="flex items-center gap-2">
            <TrendingUp className="h-6 w-6 text-primary-600" />
            My Productivity
          </h1>
          <p className="mt-1 text-sm text-surface-400">
            Your explainable productivity score for the current cycle.
          </p>
        </div>
      </div>
      <Card padding="none">
        <Card.Body>
          <p className="text-sm text-surface-400 text-center py-8">
            Productivity scoring will be implemented in <strong>Phase 4 — Tracking & Scoring</strong>.
          </p>
        </Card.Body>
      </Card>
    </div>
  );
}
