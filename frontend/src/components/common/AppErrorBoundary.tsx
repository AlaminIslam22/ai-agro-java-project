import React, { Component } from 'react';

interface AppErrorBoundaryProps {
  children: React.ReactNode;
  fallbackTitle?: string;
}

interface AppErrorBoundaryState {
  hasError: boolean;
  errorMessage: string;
}

/**
 * Prevents blank white screens if any route or component throws an unexpected runtime error.
 */
export class AppErrorBoundary extends Component<AppErrorBoundaryProps, AppErrorBoundaryState> {
  state: AppErrorBoundaryState = {
    hasError: false,
    errorMessage: '',
  };

  static getDerivedStateFromError(error: unknown): AppErrorBoundaryState {
    return {
      hasError: true,
      errorMessage: error instanceof Error ? error.message : 'An unexpected rendering error occurred.',
    };
  }

  componentDidCatch(error: unknown, info: React.ErrorInfo) {
    console.error('AgroAI UI ErrorBoundary caught error:', error, info.componentStack);
  }

  handleRetry = () => {
    this.setState({ hasError: false, errorMessage: '' });
  };

  render() {
    if (this.state.hasError) {
      return (
        <div className="min-h-[50vh] flex items-center justify-center p-6">
          <div className="max-w-md w-full bg-surface-container-lowest rounded-3xl p-6 border border-error/30 shadow-sm text-center space-y-4">
            <div className="w-14 h-14 mx-auto rounded-2xl bg-error/10 text-error flex items-center justify-center">
              <span className="material-symbols-outlined text-[30px]">error_outline</span>
            </div>
            <div className="space-y-1">
              <h2 className="text-lg font-bold text-on-surface">
                {this.props.fallbackTitle || 'Something went wrong loading this view'}
              </h2>
              <p className="text-xs text-on-surface-variant break-words">
                {this.state.errorMessage}
              </p>
            </div>
            <div className="flex flex-wrap items-center justify-center gap-2 pt-2">
              <button
                type="button"
                onClick={this.handleRetry}
                className="h-9 px-4 rounded-xl bg-primary text-on-primary text-xs font-bold"
              >
                Try Again
              </button>
              <button
                type="button"
                onClick={() => window.location.reload()}
                className="h-9 px-4 rounded-xl bg-surface-container-low border border-outline-variant/40 text-xs font-bold text-on-surface"
              >
                Reload Page
              </button>
            </div>
          </div>
        </div>
      );
    }

    return this.props.children;
  }
}
