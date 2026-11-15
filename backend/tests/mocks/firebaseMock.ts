/**
 * In-memory fake for the slice of the Firebase Admin SDK the API uses
 * (Firestore collections/docs + Auth.verifyIdToken). Lets the controller
 * and route tests run fully offline in CI without real GCP credentials.
 */

type Doc = Record<string, unknown>;

class FakeQuerySnapshot {
  constructor(public docs: { id: string; data: () => Doc }[]) {}
}

class FakeDocRef {
  constructor(private store: Map<string, Doc>, public id: string) {}

  async get() {
    const data = this.store.get(this.id);
    return {
      exists: data !== undefined,
      id: this.id,
      data: () => data as Doc,
    };
  }

  async set(data: Doc) {
    this.store.set(this.id, data);
  }

  /** Like Firestore's create(): fails with ALREADY_EXISTS (code 6) if the doc is there. */
  async create(data: Doc) {
    if (this.store.has(this.id)) {
      throw Object.assign(new Error("ALREADY_EXISTS"), { code: 6 });
    }
    this.store.set(this.id, data);
  }

  async update(data: Doc) {
    const existing = this.store.get(this.id) ?? {};
    this.store.set(this.id, { ...existing, ...data });
  }

  async delete() {
    this.store.delete(this.id);
  }
}

class FakeCollection {
  private store = new Map<string, Doc>();
  private counter = 0;
  private filters: { field: string; value: unknown }[] = [];

  doc(id?: string): FakeDocRef {
    const docId = id ?? `auto_${++this.counter}`;
    return new FakeDocRef(this.store, docId);
  }

  where(field: string, _op: string, value: unknown): FakeCollection {
    const clone = Object.create(FakeCollection.prototype) as FakeCollection;
    clone.store = this.store;
    clone.counter = this.counter;
    clone.filters = [...this.filters, { field, value }];
    return clone;
  }

  orderBy(): FakeCollection {
    return this;
  }

  limit(): FakeCollection {
    return this;
  }

  async get(): Promise<FakeQuerySnapshot> {
    const all = Array.from(this.store.entries());
    const filtered = all.filter(([, data]) =>
      this.filters.every((f) => {
        if (Array.isArray(f.value)) return f.value.includes(data[f.field]);
        return data[f.field] === f.value;
      })
    );
    return new FakeQuerySnapshot(filtered.map(([id, data]) => ({ id, data: () => data })));
  }

  seed(id: string, data: Doc) {
    this.store.set(id, data);
  }
}

class FakeTransaction {
  async get(docRef: FakeDocRef) {
    return docRef.get();
  }

  update(docRef: FakeDocRef, data: Doc) {
    // Fire-and-forget is fine here: the fake has no real concurrency to
    // guard against, so a synchronous-ish update is enough for tests.
    void docRef.update(data);
  }
}

export class FakeFirestore {
  private collections = new Map<string, FakeCollection>();

  collection(name: string): FakeCollection {
    if (!this.collections.has(name)) {
      this.collections.set(name, new FakeCollection());
    }
    return this.collections.get(name) as FakeCollection;
  }

  async runTransaction<T>(updateFunction: (transaction: FakeTransaction) => Promise<T>): Promise<T> {
    return updateFunction(new FakeTransaction());
  }
}

export const FieldValue = {
  serverTimestamp: () => "SERVER_TIMESTAMP",
};

export function createFakeAuth(uidForToken: Record<string, { uid: string; email: string }>) {
  return {
    verifyIdToken: async (token: string) => {
      const decoded = uidForToken[token];
      if (!decoded) throw new Error("invalid token");
      return decoded;
    },
    revokeRefreshTokens: async () => undefined,
  };
}
