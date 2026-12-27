import {
  collection,
  getDocs,
  limit,
  orderBy,
  query,
  startAfter,
  where,
} from 'firebase/firestore';
import { db } from '../firebaseConfig';

export const PAGE_SIZE = 20;

export const CATEGORIES = ['All', 'New Releases', 'Tizita', 'Oldies', 'Gospel', 'Eskista', 'Ethio-Jazz', 'Pop'];

/**
 * Fetches 20 songs per page from Firestore `songs` to stay strictly inside
 * the FREE Firebase Spark Plan daily read allowance.
 */
export async function fetchSongsPage({ category = 'All', cursor = null } = {}) {
  if (!db) return { songs: [], nextCursor: null, hasMore: false };

  const colRef = collection(db, 'songs');
  const constraints = [];

  if (category && category !== 'All') {
    constraints.push(where('category', '==', category));
  } else {
    constraints.push(orderBy('addedAt', 'desc'));
  }

  constraints.push(limit(PAGE_SIZE));
  if (cursor) {
    constraints.push(startAfter(cursor));
  }

  const snap = await getDocs(query(colRef, ...constraints));
  const songs = snap.docs.map((d) => {
    const data = d.data() || {};
    return {
      youtubeId: data.youtubeId || d.id,
      title: data.title || 'Untitled Track',
      artist: data.artist || 'Ethiopian Artist',
      thumbnail: data.thumbnail || `https://i.ytimg.com/vi/${d.id}/hqdefault.jpg`,
      duration: data.duration || '',
      category: data.category || 'New Releases',
      publishedAt: data.publishedAt || '',
    };
  });

  const lastDoc = snap.docs.length === PAGE_SIZE ? snap.docs[snap.docs.length - 1] : null;
  return {
    songs,
    nextCursor: lastDoc,
    hasMore: Boolean(lastDoc),
  };
}
