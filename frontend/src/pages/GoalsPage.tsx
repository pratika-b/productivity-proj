import { Target } from 'lucide-react';
import Card from '../components/ui/Card';
import Button from '../components/ui/Button';

export default function GoalsPage() {
  return (
    <div className="space-y-6 animate-fade-in">
      <div className="page-header">
        <div>
          <h1 className="flex items-center gap-2">
            <Target className="h-6 w-6 text-primary-600" />
            Goals
          </h1>
          <p className="mt-1 text-sm text-surface-400">
            Manage your OKRs and track progress.
          </p>
        </div>
        <Button variant="primary" disabled>+ New Goal (Phase 3)</Button>
      </div>
      <Card padding="none">
        <Card.Body>
          <p className="text-sm text-surface-400 text-center py-8">
            Goal management will be implemented in <strong>Phase 3 — OKR Engine</strong>.
          </p>
        </Card.Body>
      </Card>
    </div>
  );
}
