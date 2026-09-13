import { CheckSquare } from 'lucide-react';
import Card from '../components/ui/Card';
import Button from '../components/ui/Button';

export default function TasksPage() {
  return (
    <div className="space-y-6 animate-fade-in">
      <div className="page-header">
        <div>
          <h1 className="flex items-center gap-2">
            <CheckSquare className="h-6 w-6 text-primary-600" />
            Tasks
          </h1>
          <p className="mt-1 text-sm text-surface-400">
            Track actionable work items tied to your Key Results.
          </p>
        </div>
        <Button variant="primary" disabled>+ New Task (Phase 3)</Button>
      </div>
      <Card padding="none">
        <Card.Body>
          <p className="text-sm text-surface-400 text-center py-8">
            Task management will be implemented in <strong>Phase 3 — OKR Engine</strong>.
          </p>
        </Card.Body>
      </Card>
    </div>
  );
}
