using System.Diagnostics;
using System.Runtime.InteropServices;

namespace System.Collections.Generic;

/// <summary>Represents a collection of key/value pairs that are sorted by key based on the associated <see cref="T:System.Collections.Generic.IComparer`1" /> implementation.</summary>
/// <typeparam name="TKey">The type of keys in the collection.</typeparam>
/// <typeparam name="TValue">The type of values in the collection.</typeparam>
[Serializable]
[ComVisible(false)]
public class SortedList<TKey, TValue> : ICollection, IDictionary, ICollection<KeyValuePair<TKey, TValue>>, IEnumerable<KeyValuePair<TKey, TValue>>, IEnumerable, IDictionary<TKey, TValue>
{
	private enum EnumeratorMode
	{
		KEY_MODE = 0,
		VALUE_MODE = 1,
		ENTRY_MODE = 2
	}

	private sealed class Enumerator : IEnumerator, IDictionaryEnumerator, ICloneable
	{
		private SortedList<TKey, TValue> host;

		private int stamp;

		private int pos;

		private int size;

		private EnumeratorMode mode;

		private object currentKey;

		private object currentValue;

		private bool invalid;

		private static readonly string xstr = "SortedList.Enumerator: snapshot out of sync.";

		public DictionaryEntry Entry
		{
			get
			{
				if (invalid || pos >= size || pos == -1)
				{
					throw new InvalidOperationException(xstr);
				}
				return new DictionaryEntry(currentKey, currentValue);
			}
		}

		public object Key
		{
			get
			{
				if (invalid || pos >= size || pos == -1)
				{
					throw new InvalidOperationException(xstr);
				}
				return currentKey;
			}
		}

		public object Value
		{
			get
			{
				if (invalid || pos >= size || pos == -1)
				{
					throw new InvalidOperationException(xstr);
				}
				return currentValue;
			}
		}

		public object Current
		{
			get
			{
				if (invalid || pos >= size || pos == -1)
				{
					throw new InvalidOperationException(xstr);
				}
				return mode switch
				{
					EnumeratorMode.KEY_MODE => currentKey, 
					EnumeratorMode.VALUE_MODE => currentValue, 
					EnumeratorMode.ENTRY_MODE => Entry, 
					_ => throw new NotSupportedException(string.Concat(mode, " is not a supported mode.")), 
				};
			}
		}

		public Enumerator(SortedList<TKey, TValue> host, EnumeratorMode mode)
		{
			this.host = host;
			stamp = host.modificationCount;
			size = host.Count;
			this.mode = mode;
			Reset();
		}

		public Enumerator(SortedList<TKey, TValue> host)
			: this(host, EnumeratorMode.ENTRY_MODE)
		{
		}

		public void Reset()
		{
			if (host.modificationCount != stamp || invalid)
			{
				throw new InvalidOperationException(xstr);
			}
			pos = -1;
			currentKey = null;
			currentValue = null;
		}

		public bool MoveNext()
		{
			if (host.modificationCount != stamp || invalid)
			{
				throw new InvalidOperationException(xstr);
			}
			KeyValuePair<TKey, TValue>[] table = host.table;
			if (++pos < size)
			{
				KeyValuePair<TKey, TValue> keyValuePair = table[pos];
				currentKey = keyValuePair.Key;
				currentValue = keyValuePair.Value;
				return true;
			}
			currentKey = null;
			currentValue = null;
			return false;
		}

		public object Clone()
		{
			Enumerator enumerator = new Enumerator(host, mode);
			enumerator.stamp = stamp;
			enumerator.pos = pos;
			enumerator.size = size;
			enumerator.currentKey = currentKey;
			enumerator.currentValue = currentValue;
			enumerator.invalid = invalid;
			return enumerator;
		}
	}

	[Serializable]
	public struct KeyEnumerator : IEnumerator, IDisposable, IEnumerator<TKey>
	{
		private const int NOT_STARTED = -2;

		private const int FINISHED = -1;

		private SortedList<TKey, TValue> l;

		private int idx;

		private int ver;

		object IEnumerator.Current => Current;

		public TKey Current
		{
			get
			{
				if (idx < 0)
				{
					throw new InvalidOperationException();
				}
				return l.KeyAt(l.Count - 1 - idx);
			}
		}

		internal KeyEnumerator(SortedList<TKey, TValue> l)
		{
			this.l = l;
			idx = -2;
			ver = l.modificationCount;
		}

		void IEnumerator.Reset()
		{
			if (ver != l.modificationCount)
			{
				throw new InvalidOperationException("Collection was modified after the enumerator was instantiated.");
			}
			idx = -2;
		}

		public void Dispose()
		{
			idx = -2;
		}

		public bool MoveNext()
		{
			if (ver != l.modificationCount)
			{
				throw new InvalidOperationException("Collection was modified after the enumerator was instantiated.");
			}
			if (idx == -2)
			{
				idx = l.Count;
			}
			return idx != -1 && --idx != -1;
		}
	}

	[Serializable]
	public struct ValueEnumerator : IEnumerator, IDisposable, IEnumerator<TValue>
	{
		private const int NOT_STARTED = -2;

		private const int FINISHED = -1;

		private SortedList<TKey, TValue> l;

		private int idx;

		private int ver;

		object IEnumerator.Current => Current;

		public TValue Current
		{
			get
			{
				if (idx < 0)
				{
					throw new InvalidOperationException();
				}
				return l.ValueAt(l.Count - 1 - idx);
			}
		}

		internal ValueEnumerator(SortedList<TKey, TValue> l)
		{
			this.l = l;
			idx = -2;
			ver = l.modificationCount;
		}

		void IEnumerator.Reset()
		{
			if (ver != l.modificationCount)
			{
				throw new InvalidOperationException("Collection was modified after the enumerator was instantiated.");
			}
			idx = -2;
		}

		public void Dispose()
		{
			idx = -2;
		}

		public bool MoveNext()
		{
			if (ver != l.modificationCount)
			{
				throw new InvalidOperationException("Collection was modified after the enumerator was instantiated.");
			}
			if (idx == -2)
			{
				idx = l.Count;
			}
			return idx != -1 && --idx != -1;
		}
	}

	private class ListKeys : ICollection, IEnumerable, IList<TKey>, ICollection<TKey>, IEnumerable<TKey>
	{
		private sealed class GetEnumerator_003Ec__Iterator2 : IEnumerator, IDisposable, IEnumerator<object>
		{
			internal int _003Ci_003E__0;

			internal int _0024PC;

			internal object _0024current;

			internal ListKeys _003C_003Ef__this;

			object IEnumerator<object>.Current
			{
				[DebuggerHidden]
				get
				{
					return System_002ECollections_002EGeneric_002EIEnumerator_003Cobject_003E_002Eget_Current();
				}
			}

			object IEnumerator.Current
			{
				[DebuggerHidden]
				get
				{
					return _0024current;
				}
			}

			[DebuggerHidden]
			private object System_002ECollections_002EGeneric_002EIEnumerator_003Cobject_003E_002Eget_Current()
			{
				return _0024current;
			}

			public bool MoveNext()
			{
				uint num = (uint)_0024PC;
				_0024PC = -1;
				switch (num)
				{
				case 0u:
					_003Ci_003E__0 = 0;
					goto IL_0068;
				case 1u:
					{
						_003Ci_003E__0++;
						goto IL_0068;
					}
					IL_0068:
					if (_003Ci_003E__0 < _003C_003Ef__this.host.Count)
					{
						_0024current = _003C_003Ef__this.host.KeyAt(_003Ci_003E__0);
						_0024PC = 1;
						return true;
					}
					_0024PC = -1;
					break;
				}
				return false;
			}

			[DebuggerHidden]
			public void Dispose()
			{
				_0024PC = -1;
			}

			[DebuggerHidden]
			public void Reset()
			{
				throw new NotSupportedException();
			}
		}

		private SortedList<TKey, TValue> host;

		public virtual TKey this[int index]
		{
			get
			{
				return host.KeyAt(index);
			}
			set
			{
				throw new NotSupportedException("attempt to modify a key");
			}
		}

		public virtual int Count => host.Count;

		public virtual bool IsSynchronized => ((ICollection)host).IsSynchronized;

		public virtual bool IsReadOnly => true;

		public virtual object SyncRoot => ((ICollection)host).SyncRoot;

		public ListKeys(SortedList<TKey, TValue> host)
		{
			if (host == null)
			{
				throw new ArgumentNullException();
			}
			this.host = host;
		}

		[DebuggerHidden]
		IEnumerator IEnumerable.GetEnumerator()
		{
			GetEnumerator_003Ec__Iterator2 obj = new GetEnumerator_003Ec__Iterator2();
			obj._003C_003Ef__this = this;
			return obj;
		}

		public virtual void Add(TKey item)
		{
			throw new NotSupportedException();
		}

		public virtual bool Remove(TKey key)
		{
			throw new NotSupportedException();
		}

		public virtual void Clear()
		{
			throw new NotSupportedException();
		}

		public virtual void CopyTo(TKey[] array, int arrayIndex)
		{
			if (host.Count != 0)
			{
				if (array == null)
				{
					throw new ArgumentNullException("array");
				}
				if (arrayIndex < 0)
				{
					throw new ArgumentOutOfRangeException();
				}
				if (arrayIndex >= array.Length)
				{
					throw new ArgumentOutOfRangeException("arrayIndex is greater than or equal to array.Length");
				}
				if (Count > array.Length - arrayIndex)
				{
					throw new ArgumentOutOfRangeException("Not enough space in array from arrayIndex to end of array");
				}
				int num = arrayIndex;
				for (int i = 0; i < Count; i++)
				{
					array[num++] = host.KeyAt(i);
				}
			}
		}

		public virtual bool Contains(TKey item)
		{
			return host.IndexOfKey(item) > -1;
		}

		public virtual int IndexOf(TKey item)
		{
			return host.IndexOfKey(item);
		}

		public virtual void Insert(int index, TKey item)
		{
			throw new NotSupportedException();
		}

		public virtual void RemoveAt(int index)
		{
			throw new NotSupportedException();
		}

		public virtual IEnumerator<TKey> GetEnumerator()
		{
			return new KeyEnumerator(host);
		}

		public virtual void CopyTo(Array array, int arrayIndex)
		{
			host.CopyToArray(array, arrayIndex, EnumeratorMode.KEY_MODE);
		}
	}

	private class ListValues : ICollection, IEnumerable, IList<TValue>, ICollection<TValue>, IEnumerable<TValue>
	{
		private sealed class GetEnumerator_003Ec__Iterator3 : IEnumerator, IDisposable, IEnumerator<object>
		{
			internal int _003Ci_003E__0;

			internal int _0024PC;

			internal object _0024current;

			internal ListValues _003C_003Ef__this;

			object IEnumerator<object>.Current
			{
				[DebuggerHidden]
				get
				{
					return System_002ECollections_002EGeneric_002EIEnumerator_003Cobject_003E_002Eget_Current();
				}
			}

			object IEnumerator.Current
			{
				[DebuggerHidden]
				get
				{
					return _0024current;
				}
			}

			[DebuggerHidden]
			private object System_002ECollections_002EGeneric_002EIEnumerator_003Cobject_003E_002Eget_Current()
			{
				return _0024current;
			}

			public bool MoveNext()
			{
				uint num = (uint)_0024PC;
				_0024PC = -1;
				switch (num)
				{
				case 0u:
					_003Ci_003E__0 = 0;
					goto IL_0068;
				case 1u:
					{
						_003Ci_003E__0++;
						goto IL_0068;
					}
					IL_0068:
					if (_003Ci_003E__0 < _003C_003Ef__this.host.Count)
					{
						_0024current = _003C_003Ef__this.host.ValueAt(_003Ci_003E__0);
						_0024PC = 1;
						return true;
					}
					_0024PC = -1;
					break;
				}
				return false;
			}

			[DebuggerHidden]
			public void Dispose()
			{
				_0024PC = -1;
			}

			[DebuggerHidden]
			public void Reset()
			{
				throw new NotSupportedException();
			}
		}

		private SortedList<TKey, TValue> host;

		public virtual TValue this[int index]
		{
			get
			{
				return host.ValueAt(index);
			}
			set
			{
				throw new NotSupportedException("attempt to modify a key");
			}
		}

		public virtual int Count => host.Count;

		public virtual bool IsSynchronized => ((ICollection)host).IsSynchronized;

		public virtual bool IsReadOnly => true;

		public virtual object SyncRoot => ((ICollection)host).SyncRoot;

		public ListValues(SortedList<TKey, TValue> host)
		{
			if (host == null)
			{
				throw new ArgumentNullException();
			}
			this.host = host;
		}

		[DebuggerHidden]
		IEnumerator IEnumerable.GetEnumerator()
		{
			GetEnumerator_003Ec__Iterator3 obj = new GetEnumerator_003Ec__Iterator3();
			obj._003C_003Ef__this = this;
			return obj;
		}

		public virtual void Add(TValue item)
		{
			throw new NotSupportedException();
		}

		public virtual bool Remove(TValue value)
		{
			throw new NotSupportedException();
		}

		public virtual void Clear()
		{
			throw new NotSupportedException();
		}

		public virtual void CopyTo(TValue[] array, int arrayIndex)
		{
			if (host.Count != 0)
			{
				if (array == null)
				{
					throw new ArgumentNullException("array");
				}
				if (arrayIndex < 0)
				{
					throw new ArgumentOutOfRangeException();
				}
				if (arrayIndex >= array.Length)
				{
					throw new ArgumentOutOfRangeException("arrayIndex is greater than or equal to array.Length");
				}
				if (Count > array.Length - arrayIndex)
				{
					throw new ArgumentOutOfRangeException("Not enough space in array from arrayIndex to end of array");
				}
				int num = arrayIndex;
				for (int i = 0; i < Count; i++)
				{
					array[num++] = host.ValueAt(i);
				}
			}
		}

		public virtual bool Contains(TValue item)
		{
			return host.IndexOfValue(item) > -1;
		}

		public virtual int IndexOf(TValue item)
		{
			return host.IndexOfValue(item);
		}

		public virtual void Insert(int index, TValue item)
		{
			throw new NotSupportedException();
		}

		public virtual void RemoveAt(int index)
		{
			throw new NotSupportedException();
		}

		public virtual IEnumerator<TValue> GetEnumerator()
		{
			return new ValueEnumerator(host);
		}

		public virtual void CopyTo(Array array, int arrayIndex)
		{
			host.CopyToArray(array, arrayIndex, EnumeratorMode.VALUE_MODE);
		}
	}

	private sealed class GetEnumerator_003Ec__Iterator0 : IEnumerator, IDisposable, IEnumerator<KeyValuePair<TKey, TValue>>
	{
		internal int _003Ci_003E__0;

		internal KeyValuePair<TKey, TValue> _003Ccurrent_003E__1;

		internal int _0024PC;

		internal KeyValuePair<TKey, TValue> _0024current;

		internal SortedList<TKey, TValue> _003C_003Ef__this;

		KeyValuePair<TKey, TValue> IEnumerator<KeyValuePair<TKey, TValue>>.Current
		{
			[DebuggerHidden]
			get
			{
				return _0024current;
			}
		}

		object IEnumerator.Current
		{
			[DebuggerHidden]
			get
			{
				return _0024current;
			}
		}

		public bool MoveNext()
		{
			uint num = (uint)_0024PC;
			_0024PC = -1;
			switch (num)
			{
			case 0u:
				_003Ci_003E__0 = 0;
				goto IL_0089;
			case 1u:
				{
					_003Ci_003E__0++;
					goto IL_0089;
				}
				IL_0089:
				if (_003Ci_003E__0 < _003C_003Ef__this.inUse)
				{
					_003Ccurrent_003E__1 = _003C_003Ef__this.table[_003Ci_003E__0];
					_0024current = new KeyValuePair<TKey, TValue>(_003Ccurrent_003E__1.Key, _003Ccurrent_003E__1.Value);
					_0024PC = 1;
					return true;
				}
				_0024PC = -1;
				break;
			}
			return false;
		}

		[DebuggerHidden]
		public void Dispose()
		{
			_0024PC = -1;
		}

		[DebuggerHidden]
		public void Reset()
		{
			throw new NotSupportedException();
		}
	}

	private static readonly int INITIAL_SIZE = 16;

	private int inUse;

	private int modificationCount;

	private KeyValuePair<TKey, TValue>[] table;

	private IComparer<TKey> comparer;

	private int defaultCapacity;

	/// <summary>Gets a value indicating whether access to the <see cref="T:System.Collections.ICollection" /> is synchronized (thread safe).</summary>
	/// <returns>true if access to the <see cref="T:System.Collections.ICollection" /> is synchronized (thread safe); otherwise, false.  In the default implementation of <see cref="T:System.Collections.Generic.SortedList`2" />, this property always returns false.</returns>
	bool ICollection.IsSynchronized => false;

	/// <summary>Gets an object that can be used to synchronize access to the <see cref="T:System.Collections.ICollection" />.</summary>
	/// <returns>An object that can be used to synchronize access to the <see cref="T:System.Collections.ICollection" />.  In the default implementation of <see cref="T:System.Collections.Generic.SortedList`2" />, this property always returns the current instance.</returns>
	object ICollection.SyncRoot => this;

	/// <summary>Gets a value indicating whether the <see cref="T:System.Collections.IDictionary" /> has a fixed size.</summary>
	/// <returns>true if the <see cref="T:System.Collections.IDictionary" /> has a fixed size; otherwise, false.  In the default implementation of <see cref="T:System.Collections.Generic.SortedList`2" />, this property always returns false.</returns>
	bool IDictionary.IsFixedSize => false;

	/// <summary>Gets a value indicating whether the <see cref="T:System.Collections.IDictionary" /> is read-only.</summary>
	/// <returns>true if the <see cref="T:System.Collections.IDictionary" /> is read-only; otherwise, false.  In the default implementation of <see cref="T:System.Collections.Generic.SortedList`2" />, this property always returns false.</returns>
	bool IDictionary.IsReadOnly => false;

	/// <summary>Gets or sets the element with the specified key.</summary>
	/// <returns>The element with the specified key, or null if <paramref name="key" /> is not in the dictionary or <paramref name="key" /> is of a type that is not assignable to the key type <paramref name="TKey" /> of the <see cref="T:System.Collections.Generic.SortedList`2" />.</returns>
	/// <param name="key">The key of the element to get or set.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	/// <exception cref="T:System.ArgumentException">A value is being assigned, and <paramref name="key" /> is of a type that is not assignable to the key type <paramref name="TKey" /> of the <see cref="T:System.Collections.Generic.SortedList`2" />.-or-A value is being assigned, and <paramref name="value" /> is of a type that is not assignable to the value type <paramref name="TValue" /> of the <see cref="T:System.Collections.Generic.SortedList`2" />.</exception>
	object IDictionary.this[object key]
	{
		get
		{
			if (!(key is TKey))
			{
				return null;
			}
			return this[(TKey)key];
		}
		set
		{
			this[ToKey(key)] = ToValue(value);
		}
	}

	/// <summary>Gets an <see cref="T:System.Collections.ICollection" /> containing the keys of the <see cref="T:System.Collections.IDictionary" />.</summary>
	/// <returns>An <see cref="T:System.Collections.ICollection" /> containing the keys of the <see cref="T:System.Collections.IDictionary" />.</returns>
	ICollection IDictionary.Keys => new ListKeys(this);

	/// <summary>Gets an <see cref="T:System.Collections.ICollection" /> containing the values in the <see cref="T:System.Collections.IDictionary" />.</summary>
	/// <returns>An <see cref="T:System.Collections.ICollection" /> containing the values in the <see cref="T:System.Collections.IDictionary" />.</returns>
	ICollection IDictionary.Values => new ListValues(this);

	ICollection<TKey> IDictionary<TKey, TValue>.Keys => Keys;

	ICollection<TValue> IDictionary<TKey, TValue>.Values => Values;

	bool ICollection<KeyValuePair<TKey, TValue>>.IsReadOnly => false;

	/// <summary>Gets the number of key/value pairs contained in the <see cref="T:System.Collections.Generic.SortedList`2" />.</summary>
	/// <returns>The number of key/value pairs contained in the <see cref="T:System.Collections.Generic.SortedList`2" />.</returns>
	public int Count => inUse;

	/// <summary>Gets or sets the value associated with the specified key.</summary>
	/// <returns>The value associated with the specified key. If the specified key is not found, a get operation throws a <see cref="T:System.Collections.Generic.KeyNotFoundException" /> and a set operation creates a new element using the specified key.</returns>
	/// <param name="key">The key whose value to get or set.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	/// <exception cref="T:System.Collections.Generic.KeyNotFoundException">The property is retrieved and <paramref name="key" /> does not exist in the collection.</exception>
	public TValue this[TKey key]
	{
		get
		{
			if (key == null)
			{
				throw new ArgumentNullException("key");
			}
			int num = Find(key);
			if (num >= 0)
			{
				return table[num].Value;
			}
			throw new KeyNotFoundException();
		}
		set
		{
			if (key == null)
			{
				throw new ArgumentNullException("key");
			}
			PutImpl(key, value, overwrite: true);
		}
	}

	/// <summary>Gets or sets the number of elements that the <see cref="T:System.Collections.Generic.SortedList`2" /> can contain.</summary>
	/// <returns>The number of elements that the <see cref="T:System.Collections.Generic.SortedList`2" /> can contain.</returns>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <see cref="P:System.Collections.Generic.SortedList`2.Capacity" /> is set to a value that is less than <see cref="P:System.Collections.Generic.SortedList`2.Count" />.</exception>
	/// <exception cref="T:System.OutOfMemoryException">There is not enough memory available on the system.</exception>
	public int Capacity
	{
		get
		{
			return table.Length;
		}
		set
		{
			int num = table.Length;
			if (inUse > value)
			{
				throw new ArgumentOutOfRangeException("capacity too small");
			}
			if (value == 0)
			{
				KeyValuePair<TKey, TValue>[] destinationArray = new KeyValuePair<TKey, TValue>[defaultCapacity];
				Array.Copy(table, destinationArray, inUse);
				table = destinationArray;
			}
			else if (value > inUse)
			{
				KeyValuePair<TKey, TValue>[] destinationArray2 = new KeyValuePair<TKey, TValue>[value];
				Array.Copy(table, destinationArray2, inUse);
				table = destinationArray2;
			}
			else if (value > num)
			{
				KeyValuePair<TKey, TValue>[] destinationArray3 = new KeyValuePair<TKey, TValue>[value];
				Array.Copy(table, destinationArray3, num);
				table = destinationArray3;
			}
		}
	}

	/// <summary>Gets a collection containing the keys in the <see cref="T:System.Collections.Generic.SortedList`2" />.</summary>
	/// <returns>A <see cref="T:System.Collections.Generic.IList`1" /> containing the keys in the <see cref="T:System.Collections.Generic.SortedList`2" />.</returns>
	public IList<TKey> Keys => new ListKeys(this);

	/// <summary>Gets a collection containing the values in the <see cref="T:System.Collections.Generic.SortedList`2" />.</summary>
	/// <returns>A <see cref="T:System.Collections.Generic.IList`1" /> containing the values in the <see cref="T:System.Collections.Generic.SortedList`2" />.</returns>
	public IList<TValue> Values => new ListValues(this);

	/// <summary>Gets the <see cref="T:System.Collections.Generic.IComparer`1" /> for the sorted list. </summary>
	/// <returns>The <see cref="T:System.IComparable`1" /> for the current <see cref="T:System.Collections.Generic.SortedList`2" />.</returns>
	public IComparer<TKey> Comparer => comparer;

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.SortedList`2" /> class that is empty, has the default initial capacity, and uses the default <see cref="T:System.Collections.Generic.IComparer`1" />.</summary>
	public SortedList()
		: this(INITIAL_SIZE, (IComparer<TKey>)null)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.SortedList`2" /> class that is empty, has the specified initial capacity, and uses the default <see cref="T:System.Collections.Generic.IComparer`1" />.</summary>
	/// <param name="capacity">The initial number of elements that the <see cref="T:System.Collections.Generic.SortedList`2" /> can contain.</param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="capacity" /> is less than zero.</exception>
	public SortedList(int capacity)
		: this(capacity, (IComparer<TKey>)null)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.SortedList`2" /> class that is empty, has the specified initial capacity, and uses the specified <see cref="T:System.Collections.Generic.IComparer`1" />.</summary>
	/// <param name="capacity">The initial number of elements that the <see cref="T:System.Collections.Generic.SortedList`2" /> can contain.</param>
	/// <param name="comparer">The <see cref="T:System.Collections.Generic.IComparer`1" /> implementation to use when comparing keys.-or-null to use the default <see cref="T:System.Collections.Generic.Comparer`1" /> for the type of the key.</param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="capacity" /> is less than zero.</exception>
	public SortedList(int capacity, IComparer<TKey> comparer)
	{
		if (capacity < 0)
		{
			throw new ArgumentOutOfRangeException("initialCapacity");
		}
		if (capacity == 0)
		{
			defaultCapacity = 0;
		}
		else
		{
			defaultCapacity = INITIAL_SIZE;
		}
		Init(comparer, capacity, forceSize: true);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.SortedList`2" /> class that is empty, has the default initial capacity, and uses the specified <see cref="T:System.Collections.Generic.IComparer`1" />.</summary>
	/// <param name="comparer">The <see cref="T:System.Collections.Generic.IComparer`1" /> implementation to use when comparing keys.-or-null to use the default <see cref="T:System.Collections.Generic.Comparer`1" /> for the type of the key.</param>
	public SortedList(IComparer<TKey> comparer)
		: this(INITIAL_SIZE, comparer)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.SortedList`2" /> class that contains elements copied from the specified <see cref="T:System.Collections.Generic.IDictionary`2" />, has sufficient capacity to accommodate the number of elements copied, and uses the default <see cref="T:System.Collections.Generic.IComparer`1" />.</summary>
	/// <param name="dictionary">The <see cref="T:System.Collections.Generic.IDictionary`2" /> whose elements are copied to the new <see cref="T:System.Collections.Generic.SortedList`2" />.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="dictionary" /> is null.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="dictionary" /> contains one or more duplicate keys.</exception>
	public SortedList(IDictionary<TKey, TValue> dictionary)
		: this(dictionary, (IComparer<TKey>)null)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.SortedList`2" /> class that contains elements copied from the specified <see cref="T:System.Collections.Generic.IDictionary`2" />, has sufficient capacity to accommodate the number of elements copied, and uses the specified <see cref="T:System.Collections.Generic.IComparer`1" />.</summary>
	/// <param name="dictionary">The <see cref="T:System.Collections.Generic.IDictionary`2" /> whose elements are copied to the new <see cref="T:System.Collections.Generic.SortedList`2" />.</param>
	/// <param name="comparer">The <see cref="T:System.Collections.Generic.IComparer`1" /> implementation to use when comparing keys.-or-null to use the default <see cref="T:System.Collections.Generic.Comparer`1" /> for the type of the key.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="dictionary" /> is null.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="dictionary" /> contains one or more duplicate keys.</exception>
	public SortedList(IDictionary<TKey, TValue> dictionary, IComparer<TKey> comparer)
	{
		if (dictionary == null)
		{
			throw new ArgumentNullException("dictionary");
		}
		Init(comparer, dictionary.Count, forceSize: true);
		foreach (KeyValuePair<TKey, TValue> item in dictionary)
		{
			Add(item.Key, item.Value);
		}
	}

	void ICollection<KeyValuePair<TKey, TValue>>.Clear()
	{
		defaultCapacity = INITIAL_SIZE;
		table = new KeyValuePair<TKey, TValue>[defaultCapacity];
		inUse = 0;
		modificationCount++;
	}

	void ICollection<KeyValuePair<TKey, TValue>>.CopyTo(KeyValuePair<TKey, TValue>[] array, int arrayIndex)
	{
		if (Count == 0)
		{
			return;
		}
		if (array == null)
		{
			throw new ArgumentNullException();
		}
		if (arrayIndex < 0)
		{
			throw new ArgumentOutOfRangeException();
		}
		if (arrayIndex >= array.Length)
		{
			throw new ArgumentNullException("arrayIndex is greater than or equal to array.Length");
		}
		if (Count > array.Length - arrayIndex)
		{
			throw new ArgumentNullException("Not enough space in array from arrayIndex to end of array");
		}
		int num = arrayIndex;
		using IEnumerator<KeyValuePair<TKey, TValue>> enumerator = GetEnumerator();
		while (enumerator.MoveNext())
		{
			KeyValuePair<TKey, TValue> current = enumerator.Current;
			array[num++] = current;
		}
	}

	void ICollection<KeyValuePair<TKey, TValue>>.Add(KeyValuePair<TKey, TValue> keyValuePair)
	{
		Add(keyValuePair.Key, keyValuePair.Value);
	}

	bool ICollection<KeyValuePair<TKey, TValue>>.Contains(KeyValuePair<TKey, TValue> keyValuePair)
	{
		int num = Find(keyValuePair.Key);
		if (num >= 0)
		{
			return Comparer<KeyValuePair<TKey, TValue>>.Default.Compare(table[num], keyValuePair) == 0;
		}
		return false;
	}

	bool ICollection<KeyValuePair<TKey, TValue>>.Remove(KeyValuePair<TKey, TValue> keyValuePair)
	{
		int num = Find(keyValuePair.Key);
		if (num >= 0 && Comparer<KeyValuePair<TKey, TValue>>.Default.Compare(table[num], keyValuePair) == 0)
		{
			RemoveAt(num);
			return true;
		}
		return false;
	}

	[DebuggerHidden]
	IEnumerator<KeyValuePair<TKey, TValue>> IEnumerable<KeyValuePair<TKey, TValue>>.GetEnumerator()
	{
		GetEnumerator_003Ec__Iterator0 obj = new GetEnumerator_003Ec__Iterator0();
		obj._003C_003Ef__this = this;
		return obj;
	}

	/// <summary>Returns an enumerator that iterates through a collection.</summary>
	/// <returns>An <see cref="T:System.Collections.IEnumerator" /> that can be used to iterate through the collection.</returns>
	IEnumerator IEnumerable.GetEnumerator()
	{
		return GetEnumerator();
	}

	/// <summary>Adds an element with the provided key and value to the <see cref="T:System.Collections.IDictionary" />.</summary>
	/// <param name="key">The <see cref="T:System.Object" /> to use as the key of the element to add.</param>
	/// <param name="value">The <see cref="T:System.Object" /> to use as the value of the element to add.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="key" /> is of a type that is not assignable to the key type <paramref name="TKey" /> of the <see cref="T:System.Collections.IDictionary" />.-or-<paramref name="value" /> is of a type that is not assignable to the value type <paramref name="TValue" /> of the <see cref="T:System.Collections.IDictionary" />.-or-An element with the same key already exists in the <see cref="T:System.Collections.IDictionary" />.</exception>
	void IDictionary.Add(object key, object value)
	{
		PutImpl(ToKey(key), ToValue(value), overwrite: false);
	}

	/// <summary>Determines whether the <see cref="T:System.Collections.IDictionary" /> contains an element with the specified key.</summary>
	/// <returns>true if the <see cref="T:System.Collections.IDictionary" /> contains an element with the key; otherwise, false.</returns>
	/// <param name="key">The key to locate in the <see cref="T:System.Collections.IDictionary" />.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	bool IDictionary.Contains(object key)
	{
		if (key == null)
		{
			throw new ArgumentNullException();
		}
		if (!(key is TKey))
		{
			return false;
		}
		return Find((TKey)key) >= 0;
	}

	/// <summary>Returns an <see cref="T:System.Collections.IDictionaryEnumerator" /> for the <see cref="T:System.Collections.IDictionary" />.</summary>
	/// <returns>An <see cref="T:System.Collections.IDictionaryEnumerator" /> for the <see cref="T:System.Collections.IDictionary" />.</returns>
	IDictionaryEnumerator IDictionary.GetEnumerator()
	{
		return new Enumerator(this, EnumeratorMode.ENTRY_MODE);
	}

	/// <summary>Removes the element with the specified key from the <see cref="T:System.Collections.IDictionary" />.</summary>
	/// <param name="key">The key of the element to remove.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	void IDictionary.Remove(object key)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		if (key is TKey)
		{
			int num = IndexOfKey((TKey)key);
			if (num >= 0)
			{
				RemoveAt(num);
			}
		}
	}

	/// <summary>Copies the elements of the <see cref="T:System.Collections.ICollection" /> to an <see cref="T:System.Array" />, starting at a particular <see cref="T:System.Array" /> index.</summary>
	/// <param name="array">The one-dimensional <see cref="T:System.Array" /> that is the destination of the elements copied from <see cref="T:System.Collections.ICollection" />. The <see cref="T:System.Array" /> must have zero-based indexing.</param>
	/// <param name="arrayIndex">The zero-based index in <paramref name="array" /> at which copying begins.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="array" /> is null.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="arrayIndex" /> is less than zero.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="array" /> is multidimensional.-or-<paramref name="array" /> does not have zero-based indexing.-or-The number of elements in the source <see cref="T:System.Collections.ICollection" /> is greater than the available space from <paramref name="arrayIndex" /> to the end of the destination <paramref name="array" />.-or-The type of the source <see cref="T:System.Collections.ICollection" /> cannot be cast automatically to the type of the destination <paramref name="array" />.</exception>
	void ICollection.CopyTo(Array array, int arrayIndex)
	{
		if (Count != 0)
		{
			if (array == null)
			{
				throw new ArgumentNullException();
			}
			if (arrayIndex < 0)
			{
				throw new ArgumentOutOfRangeException();
			}
			if (array.Rank > 1)
			{
				throw new ArgumentException("array is multi-dimensional");
			}
			if (arrayIndex >= array.Length)
			{
				throw new ArgumentNullException("arrayIndex is greater than or equal to array.Length");
			}
			if (Count > array.Length - arrayIndex)
			{
				throw new ArgumentNullException("Not enough space in array from arrayIndex to end of array");
			}
			IEnumerator<KeyValuePair<TKey, TValue>> enumerator = GetEnumerator();
			int num = arrayIndex;
			while (enumerator.MoveNext())
			{
				array.SetValue(enumerator.Current, num++);
			}
		}
	}

	/// <summary>Adds an element with the specified key and value into the <see cref="T:System.Collections.Generic.SortedList`2" />.</summary>
	/// <param name="key">The key of the element to add.</param>
	/// <param name="value">The value of the element to add. The value can be null for reference types.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	/// <exception cref="T:System.ArgumentException">An element with the same key already exists in the <see cref="T:System.Collections.Generic.SortedList`2" />.</exception>
	public void Add(TKey key, TValue value)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		PutImpl(key, value, overwrite: false);
	}

	/// <summary>Determines whether the <see cref="T:System.Collections.Generic.SortedList`2" /> contains a specific key.</summary>
	/// <returns>true if the <see cref="T:System.Collections.Generic.SortedList`2" /> contains an element with the specified key; otherwise, false.</returns>
	/// <param name="key">The key to locate in the <see cref="T:System.Collections.Generic.SortedList`2" />.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	public bool ContainsKey(TKey key)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		return Find(key) >= 0;
	}

	/// <summary>Returns an enumerator that iterates through the <see cref="T:System.Collections.Generic.SortedList`2" />.</summary>
	/// <returns>An <see cref="T:System.Collections.Generic.IEnumerator`1" /> of type <see cref="T:System.Collections.Generic.KeyValuePair`2" /> for the <see cref="T:System.Collections.Generic.SortedList`2" />.</returns>
	public IEnumerator<KeyValuePair<TKey, TValue>> GetEnumerator()
	{
		for (int i = 0; i < inUse; i++)
		{
			KeyValuePair<TKey, TValue> current = table[i];
			yield return new KeyValuePair<TKey, TValue>(current.Key, current.Value);
		}
	}

	/// <summary>Removes the element with the specified key from the <see cref="T:System.Collections.Generic.SortedList`2" />.</summary>
	/// <returns>true if the element is successfully removed; otherwise, false.  This method also returns false if <paramref name="key" /> was not found in the original <see cref="T:System.Collections.Generic.SortedList`2" />.</returns>
	/// <param name="key">The key of the element to remove.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	public bool Remove(TKey key)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		int num = IndexOfKey(key);
		if (num >= 0)
		{
			RemoveAt(num);
			return true;
		}
		return false;
	}

	/// <summary>Removes all elements from the <see cref="T:System.Collections.Generic.SortedList`2" />.</summary>
	public void Clear()
	{
		defaultCapacity = INITIAL_SIZE;
		table = new KeyValuePair<TKey, TValue>[defaultCapacity];
		inUse = 0;
		modificationCount++;
	}

	/// <summary>Removes the element at the specified index of the <see cref="T:System.Collections.Generic.SortedList`2" />.</summary>
	/// <param name="index">The zero-based index of the element to remove.</param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero.-or-<paramref name="index" /> is equal to or greater than <see cref="P:System.Collections.Generic.SortedList`2.Count" />.</exception>
	public void RemoveAt(int index)
	{
		KeyValuePair<TKey, TValue>[] array = table;
		int count = Count;
		if (index >= 0 && index < count)
		{
			if (index != count - 1)
			{
				Array.Copy(array, index + 1, array, index, count - 1 - index);
			}
			else
			{
				array[index] = default;
			}
			inUse--;
			modificationCount++;
			return;
		}
		throw new ArgumentOutOfRangeException("index out of range");
	}

	/// <summary>Searches for the specified key and returns the zero-based index within the entire <see cref="T:System.Collections.Generic.SortedList`2" />.</summary>
	/// <returns>The zero-based index of <paramref name="key" /> within the entire <see cref="T:System.Collections.Generic.SortedList`2" />, if found; otherwise, -1.</returns>
	/// <param name="key">The key to locate in the <see cref="T:System.Collections.Generic.SortedList`2" />.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	public int IndexOfKey(TKey key)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		int num = 0;
		try
		{
			num = Find(key);
		}
		catch (Exception)
		{
			throw new InvalidOperationException();
		}
		return num | (num >> 31);
	}

	/// <summary>Searches for the specified value and returns the zero-based index of the first occurrence within the entire <see cref="T:System.Collections.Generic.SortedList`2" />.</summary>
	/// <returns>The zero-based index of the first occurrence of <paramref name="value" /> within the entire <see cref="T:System.Collections.Generic.SortedList`2" />, if found; otherwise, -1.</returns>
	/// <param name="value">The value to locate in the <see cref="T:System.Collections.Generic.SortedList`2" />.  The value can be null for reference types.</param>
	public int IndexOfValue(TValue value)
	{
		if (inUse == 0)
		{
			return -1;
		}
		for (int i = 0; i < inUse; i++)
		{
			KeyValuePair<TKey, TValue> keyValuePair = table[i];
			if (object.Equals(value, keyValuePair.Value))
			{
				return i;
			}
		}
		return -1;
	}

	/// <summary>Determines whether the <see cref="T:System.Collections.Generic.SortedList`2" /> contains a specific value.</summary>
	/// <returns>true if the <see cref="T:System.Collections.Generic.SortedList`2" /> contains an element with the specified value; otherwise, false.</returns>
	/// <param name="value">The value to locate in the <see cref="T:System.Collections.Generic.SortedList`2" />. The value can be null for reference types.</param>
	public bool ContainsValue(TValue value)
	{
		return IndexOfValue(value) >= 0;
	}

	/// <summary>Sets the capacity to the actual number of elements in the <see cref="T:System.Collections.Generic.SortedList`2" />, if that number is less than 90 percent of current capacity.</summary>
	public void TrimExcess()
	{
		if ((double)inUse < (double)table.Length * 0.9)
		{
			Capacity = inUse;
		}
	}

	/// <summary>Gets the value associated with the specified key.</summary>
	/// <returns>true if the <see cref="T:System.Collections.Generic.SortedList`2" /> contains an element with the specified key; otherwise, false.</returns>
	/// <param name="key">The key whose value to get.</param>
	/// <param name="value">When this method returns, the value associated with the specified key, if the key is found; otherwise, the default value for the type of the <paramref name="value" /> parameter. This parameter is passed uninitialized.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	public bool TryGetValue(TKey key, out TValue value)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		int num = Find(key);
		if (num >= 0)
		{
			value = table[num].Value;
			return true;
		}
		value = default;
		return false;
	}

	private void EnsureCapacity(int n, int free)
	{
		KeyValuePair<TKey, TValue>[] array = table;
		KeyValuePair<TKey, TValue>[] array2 = null;
		int capacity = Capacity;
		bool flag = free >= 0 && free < Count;
		if (n > capacity)
		{
			array2 = new KeyValuePair<TKey, TValue>[n << 1];
		}
		if (array2 != null)
		{
			if (flag)
			{
				int num = free;
				if (num > 0)
				{
					Array.Copy(array, 0, array2, 0, num);
				}
				num = Count - free;
				if (num > 0)
				{
					Array.Copy(array, free, array2, free + 1, num);
				}
			}
			else
			{
				Array.Copy(array, array2, Count);
			}
			table = array2;
		}
		else if (flag)
		{
			Array.Copy(array, free, array, free + 1, Count - free);
		}
	}

	private void PutImpl(TKey key, TValue value, bool overwrite)
	{
		if (key == null)
		{
			throw new ArgumentNullException("null key");
		}
		KeyValuePair<TKey, TValue>[] array = table;
		int num = -1;
		try
		{
			num = Find(key);
		}
		catch (Exception)
		{
			throw new InvalidOperationException();
		}
		if (num >= 0)
		{
			if (!overwrite)
			{
				throw new ArgumentException("element already exists");
			}
			ref KeyValuePair<TKey, TValue> reference = ref array[num];
			reference = new KeyValuePair<TKey, TValue>(key, value);
			modificationCount++;
			return;
		}
		num = ~num;
		if (num > Capacity + 1)
		{
			throw new Exception(string.Concat("SortedList::internal error (", key, ", ", value, ") at [", num, "]"));
		}
		EnsureCapacity(Count + 1, num);
		array = table;
		ref KeyValuePair<TKey, TValue> reference2 = ref array[num];
		reference2 = new KeyValuePair<TKey, TValue>(key, value);
		inUse++;
		modificationCount++;
	}

	private void Init(IComparer<TKey> comparer, int capacity, bool forceSize)
	{
		if (comparer == null)
		{
			comparer = Comparer<TKey>.Default;
		}
		this.comparer = comparer;
		if (!forceSize && capacity < defaultCapacity)
		{
			capacity = defaultCapacity;
		}
		table = new KeyValuePair<TKey, TValue>[capacity];
		inUse = 0;
		modificationCount = 0;
	}

	private void CopyToArray(Array arr, int i, EnumeratorMode mode)
	{
		if (arr == null)
		{
			throw new ArgumentNullException("arr");
		}
		if (i < 0 || i + Count > arr.Length)
		{
			throw new ArgumentOutOfRangeException("i");
		}
		IEnumerator enumerator = new Enumerator(this, mode);
		while (enumerator.MoveNext())
		{
			arr.SetValue(enumerator.Current, i++);
		}
	}

	private int Find(TKey key)
	{
		KeyValuePair<TKey, TValue>[] array = table;
		int count = Count;
		if (count == 0)
		{
			return -1;
		}
		int num = 0;
		int num2 = count - 1;
		while (num <= num2)
		{
			int num3 = num + num2 >> 1;
			int num4 = comparer.Compare(array[num3].Key, key);
			if (num4 == 0)
			{
				return num3;
			}
			if (num4 < 0)
			{
				num = num3 + 1;
			}
			else
			{
				num2 = num3 - 1;
			}
		}
		return ~num;
	}

	private TKey ToKey(object key)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		if (!(key is TKey))
		{
			throw new ArgumentException(string.Concat("The value \"", key, "\" isn't of type \"", typeof(TKey), "\" and can't be used in this generic collection."), "key");
		}
		return (TKey)key;
	}

	private TValue ToValue(object value)
	{
		if (!(value is TValue))
		{
			throw new ArgumentException(string.Concat("The value \"", value, "\" isn't of type \"", typeof(TValue), "\" and can't be used in this generic collection."), "value");
		}
		return (TValue)value;
	}

	internal TKey KeyAt(int index)
	{
		if (index >= 0 && index < Count)
		{
			return table[index].Key;
		}
		throw new ArgumentOutOfRangeException("Index out of range");
	}

	internal TValue ValueAt(int index)
	{
		if (index >= 0 && index < Count)
		{
			return table[index].Value;
		}
		throw new ArgumentOutOfRangeException("Index out of range");
	}
}
