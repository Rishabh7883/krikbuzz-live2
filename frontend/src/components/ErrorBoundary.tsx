import { Component, type ReactNode } from 'react';

export class ErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  render() {
    if (!this.state.failed) return this.props.children;
    return (
      <main className="list">
        <div className="notice glass" role="alert">
          <h1>This page stopped working.</h1>
          <button className="button primary" onClick={() => location.reload()}>Reload</button>
        </div>
      </main>
    );
  }
}
