import React from 'react';
import { recordCrashReport } from '../lib/crashReporter';

interface ErrorBoundaryState {
  hasError: boolean;
}

export class ErrorBoundary extends React.Component<
  { children: React.ReactNode },
  ErrorBoundaryState
> {
  override state: ErrorBoundaryState = { hasError: false };

  static getDerivedStateFromError(): ErrorBoundaryState {
    return { hasError: true };
  }

  override componentDidCatch(error: Error): void {
    recordCrashReport(error, 'react-boundary');
  }

  override render() {
    if (this.state.hasError) {
      return (
        <div className="mx-auto my-20 max-w-md rounded-2xl border border-line bg-white p-6 shadow-sm space-y-4">
          <div className="space-y-1.5">
            <h1 className="font-display text-xl font-extrabold text-ink">
              Something went wrong
            </h1>
            <p className="text-sm leading-relaxed text-ink-muted">
              This screen hit an unexpected error. Your saved bills are safe. Try reloading or
              returning to the home screen.
            </p>
          </div>
          <div className="flex flex-wrap gap-2.5">
            <button
              type="button"
              onClick={() => window.location.reload()}
              className="bs-btn-primary"
            >
              Reload page
            </button>
            <button
              type="button"
              onClick={() => {
                this.setState({ hasError: false });
                window.location.assign('/');
              }}
              className="bs-btn-secondary"
            >
              Go home
            </button>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}
