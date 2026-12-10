import { useCallback, useEffect, useState } from 'react';
import { AuthChallenge } from './pages/AuthChallenge';
import { DeckEditor } from './pages/DeckEditor';
import { LibraryApp } from './pages/LibraryApp';
import { API_BASE, createSecuredFetch, getJson } from './lib/api';
import { deckIdFromPath, useLocationPath } from './lib/router';
import './styles.css';

function App() {
  const [session, setSession] = useState(null);

  const refreshSession = useCallback(async () => {
    const nextSession = await getJson(`${API_BASE}/auth/session`, 'Could not check your session');
    setSession(nextSession);
    return nextSession;
  }, []);

  useEffect(() => {
    refreshSession().catch(() => setSession({ authenticated: false }));
  }, [refreshSession]);

  async function signOut() {
    // The client always drops to signed-out state locally, whether or not the
    // server call succeeds, so nothing reads the response. It goes through the
    // secured fetch so that a stale CSRF token is renewed rather than leaving
    // the server session (and remember-me cookie) signed in.
    await createSecuredFetch(session, () => {})(`${API_BASE}/auth/logout`, { method: 'POST' })
      .catch(() => {});
    setSession({ authenticated: false });
  }

  const path = useLocationPath();
  const deckId = deckIdFromPath(path);

  if (session === null) return <div className="session-loading">Opening DeckSuggester…</div>;
  if (!session.authenticated) return <AuthChallenge onAuthenticated={refreshSession} />;
  if (deckId) {
    return <DeckEditor session={session} deckId={deckId} onSignOut={signOut}
      onUnauthenticated={() => setSession({ authenticated: false })} />;
  }
  return <LibraryApp session={session} onSignOut={signOut}
    onUnauthenticated={() => setSession({ authenticated: false })} />;
}

export default App;
