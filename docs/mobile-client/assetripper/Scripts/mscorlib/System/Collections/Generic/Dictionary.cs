using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Runtime.Serialization;

namespace System.Collections.Generic;

/// <summary>Represents a collection of keys and values.</summary>
/// <typeparam name="TKey">The type of the keys in the dictionary.</typeparam>
/// <typeparam name="TValue">The type of the values in the dictionary.</typeparam>
/// <filterpriority>1</filterpriority>
[Serializable]
[DebuggerTypeProxy(typeof(CollectionDebuggerView<, >))]
[DebuggerDisplay("Count={Count}")]
[ComVisible(false)]
public class Dictionary<TKey, TValue> : IEnumerable, ISerializable, ICollection, ICollection<KeyValuePair<TKey, TValue>>, IEnumerable<KeyValuePair<TKey, TValue>>, IDictionary<TKey, TValue>, IDictionary, IDeserializationCallback
{
	[Serializable]
	private class ShimEnumerator : IEnumerator, IDictionaryEnumerator
	{
		private Enumerator host_enumerator;

		public DictionaryEntry Entry => ((IDictionaryEnumerator)host_enumerator).Entry;

		public object Key => host_enumerator.Current.Key;

		public object Value => host_enumerator.Current.Value;

		public object Current => Entry;

		public ShimEnumerator(Dictionary<TKey, TValue> host)
		{
			host_enumerator = host.GetEnumerator();
		}

		public void Dispose()
		{
			host_enumerator.Dispose();
		}

		public bool MoveNext()
		{
			return host_enumerator.MoveNext();
		}

		public void Reset()
		{
			host_enumerator.Reset();
		}
	}

	/// <summary>Enumerates the elements of a <see cref="T:System.Collections.Generic.Dictionary`2" />.</summary>
	[Serializable]
	public struct Enumerator : IEnumerator, IDisposable, IEnumerator<KeyValuePair<TKey, TValue>>, IDictionaryEnumerator
	{
		private Dictionary<TKey, TValue> dictionary;

		private int next;

		private int stamp;

		internal KeyValuePair<TKey, TValue> current;

		/// <summary>Gets the element at the current position of the enumerator.</summary>
		/// <returns>The element in the collection at the current position of the enumerator, as an <see cref="T:System.Object" />.</returns>
		/// <exception cref="T:System.InvalidOperationException">The enumerator is positioned before the first element of the collection or after the last element. </exception>
		object IEnumerator.Current
		{
			get
			{
				VerifyCurrent();
				return current;
			}
		}

		/// <summary>Gets the element at the current position of the enumerator.</summary>
		/// <returns>The element in the dictionary at the current position of the enumerator, as a <see cref="T:System.Collections.DictionaryEntry" />.</returns>
		/// <exception cref="T:System.InvalidOperationException">The enumerator is positioned before the first element of the collection or after the last element. </exception>
		DictionaryEntry IDictionaryEnumerator.Entry
		{
			get
			{
				VerifyCurrent();
				return new DictionaryEntry(current.Key, current.Value);
			}
		}

		/// <summary>Gets the key of the element at the current position of the enumerator.</summary>
		/// <returns>The key of the element in the dictionary at the current position of the enumerator.</returns>
		/// <exception cref="T:System.InvalidOperationException">The enumerator is positioned before the first element of the collection or after the last element. </exception>
		object IDictionaryEnumerator.Key => CurrentKey;

		/// <summary>Gets the value of the element at the current position of the enumerator.</summary>
		/// <returns>The value of the element in the dictionary at the current position of the enumerator.</returns>
		/// <exception cref="T:System.InvalidOperationException">The enumerator is positioned before the first element of the collection or after the last element. </exception>
		object IDictionaryEnumerator.Value => CurrentValue;

		/// <summary>Gets the element at the current position of the enumerator.</summary>
		/// <returns>The element in the <see cref="T:System.Collections.Generic.Dictionary`2" /> at the current position of the enumerator.</returns>
		public KeyValuePair<TKey, TValue> Current => current;

		internal TKey CurrentKey
		{
			get
			{
				VerifyCurrent();
				return current.Key;
			}
		}

		internal TValue CurrentValue
		{
			get
			{
				VerifyCurrent();
				return current.Value;
			}
		}

		internal Enumerator(Dictionary<TKey, TValue> dictionary)
		{
			this.dictionary = dictionary;
			stamp = dictionary.generation;
		}

		/// <summary>Sets the enumerator to its initial position, which is before the first element in the collection.</summary>
		/// <exception cref="T:System.InvalidOperationException">The collection was modified after the enumerator was created. </exception>
		void IEnumerator.Reset()
		{
			Reset();
		}

		/// <summary>Advances the enumerator to the next element of the <see cref="T:System.Collections.Generic.Dictionary`2" />.</summary>
		/// <returns>true if the enumerator was successfully advanced to the next element; false if the enumerator has passed the end of the collection.</returns>
		/// <exception cref="T:System.InvalidOperationException">The collection was modified after the enumerator was created. </exception>
		public bool MoveNext()
		{
			VerifyState();
			if (next < 0)
			{
				return false;
			}
			while (next < dictionary.touchedSlots)
			{
				int num = next++;
				if ((dictionary.linkSlots[num].HashCode & int.MinValue) != 0)
				{
					current = new KeyValuePair<TKey, TValue>(dictionary.keySlots[num], dictionary.valueSlots[num]);
					return true;
				}
			}
			next = -1;
			return false;
		}

		internal void Reset()
		{
			VerifyState();
			next = 0;
		}

		private void VerifyState()
		{
			if (dictionary == null)
			{
				throw new ObjectDisposedException(null);
			}
			if (dictionary.generation != stamp)
			{
				throw new InvalidOperationException("out of sync");
			}
		}

		private void VerifyCurrent()
		{
			VerifyState();
			if (next <= 0)
			{
				throw new InvalidOperationException("Current is not valid");
			}
		}

		/// <summary>Releases all resources used by the <see cref="T:System.Collections.Generic.Dictionary`2.Enumerator" />.</summary>
		public void Dispose()
		{
			dictionary = null;
		}
	}

	/// <summary>Represents the collection of keys in a <see cref="T:System.Collections.Generic.Dictionary`2" />. This class cannot be inherited. </summary>
	[Serializable]
	[DebuggerDisplay("Count={Count}")]
	[DebuggerTypeProxy(typeof(CollectionDebuggerView<, >))]
	public sealed class KeyCollection : IEnumerable, ICollection, ICollection<TKey>, IEnumerable<TKey>
	{
		/// <summary>Enumerates the elements of a <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" />.</summary>
		[Serializable]
		public struct Enumerator : IEnumerator, IDisposable, IEnumerator<TKey>
		{
			private Dictionary<TKey, TValue>.Enumerator host_enumerator;

			/// <summary>Gets the element at the current position of the enumerator.</summary>
			/// <returns>The element in the collection at the current position of the enumerator.</returns>
			/// <exception cref="T:System.InvalidOperationException">The enumerator is positioned before the first element of the collection or after the last element. </exception>
			object IEnumerator.Current => host_enumerator.CurrentKey;

			/// <summary>Gets the element at the current position of the enumerator.</summary>
			/// <returns>The element in the <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" /> at the current position of the enumerator.</returns>
			public TKey Current => host_enumerator.current.Key;

			internal Enumerator(Dictionary<TKey, TValue> host)
			{
				host_enumerator = host.GetEnumerator();
			}

			/// <summary>Sets the enumerator to its initial position, which is before the first element in the collection.</summary>
			/// <exception cref="T:System.InvalidOperationException">The collection was modified after the enumerator was created. </exception>
			void IEnumerator.Reset()
			{
				host_enumerator.Reset();
			}

			/// <summary>Releases all resources used by the <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection.Enumerator" />.</summary>
			public void Dispose()
			{
				host_enumerator.Dispose();
			}

			/// <summary>Advances the enumerator to the next element of the <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" />.</summary>
			/// <returns>true if the enumerator was successfully advanced to the next element; false if the enumerator has passed the end of the collection.</returns>
			/// <exception cref="T:System.InvalidOperationException">The collection was modified after the enumerator was created. </exception>
			public bool MoveNext()
			{
				return host_enumerator.MoveNext();
			}
		}

		private Dictionary<TKey, TValue> dictionary;

		bool ICollection<TKey>.IsReadOnly => true;

		/// <summary>Gets a value indicating whether access to the <see cref="T:System.Collections.ICollection" /> is synchronized (thread safe).</summary>
		/// <returns>true if access to the <see cref="T:System.Collections.ICollection" /> is synchronized (thread safe); otherwise, false.  In the default implementation of <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" />, this property always returns false.</returns>
		bool ICollection.IsSynchronized => false;

		/// <summary>Gets an object that can be used to synchronize access to the <see cref="T:System.Collections.ICollection" />.</summary>
		/// <returns>An object that can be used to synchronize access to the <see cref="T:System.Collections.ICollection" />.  In the default implementation of <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" />, this property always returns the current instance.</returns>
		object ICollection.SyncRoot => ((ICollection)dictionary).SyncRoot;

		/// <summary>Gets the number of elements contained in the <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" />.</summary>
		/// <returns>The number of elements contained in the <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" />.Retrieving the value of this property is an O(1) operation.</returns>
		public int Count => dictionary.Count;

		/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" /> class that reflects the keys in the specified <see cref="T:System.Collections.Generic.Dictionary`2" />.</summary>
		/// <param name="dictionary">The <see cref="T:System.Collections.Generic.Dictionary`2" /> whose keys are reflected in the new <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" />.</param>
		/// <exception cref="T:System.ArgumentNullException">
		///   <paramref name="dictionary" /> is null.</exception>
		public KeyCollection(Dictionary<TKey, TValue> dictionary)
		{
			if (dictionary == null)
			{
				throw new ArgumentNullException("dictionary");
			}
			this.dictionary = dictionary;
		}

		void ICollection<TKey>.Add(TKey item)
		{
			throw new NotSupportedException("this is a read-only collection");
		}

		void ICollection<TKey>.Clear()
		{
			throw new NotSupportedException("this is a read-only collection");
		}

		bool ICollection<TKey>.Contains(TKey item)
		{
			return dictionary.ContainsKey(item);
		}

		bool ICollection<TKey>.Remove(TKey item)
		{
			throw new NotSupportedException("this is a read-only collection");
		}

		IEnumerator<TKey> IEnumerable<TKey>.GetEnumerator()
		{
			return GetEnumerator();
		}

		/// <summary>Copies the elements of the <see cref="T:System.Collections.ICollection" /> to an <see cref="T:System.Array" />, starting at a particular <see cref="T:System.Array" /> index.</summary>
		/// <param name="array">The one-dimensional <see cref="T:System.Array" /> that is the destination of the elements copied from <see cref="T:System.Collections.ICollection" />. The <see cref="T:System.Array" /> must have zero-based indexing.</param>
		/// <param name="index">The zero-based index in <paramref name="array" /> at which copying begins.</param>
		/// <exception cref="T:System.ArgumentNullException">
		///   <paramref name="array" /> is null.</exception>
		/// <exception cref="T:System.ArgumentOutOfRangeException">
		///   <paramref name="index" /> is less than zero.</exception>
		/// <exception cref="T:System.ArgumentException">
		///   <paramref name="array" /> is multidimensional.-or-<paramref name="array" /> does not have zero-based indexing.-or-The number of elements in the source <see cref="T:System.Collections.ICollection" /> is greater than the available space from <paramref name="index" /> to the end of the destination <paramref name="array" />.-or-The type of the source <see cref="T:System.Collections.ICollection" /> cannot be cast automatically to the type of the destination <paramref name="array" />.</exception>
		void ICollection.CopyTo(Array array, int index)
		{
			if (array is TKey[] array2)
			{
				CopyTo(array2, index);
				return;
			}
			dictionary.CopyToCheck(array, index);
			dictionary.Do_ICollectionCopyTo(array, index, Dictionary<TKey, TValue>.pick_key);
		}

		/// <summary>Returns an enumerator that iterates through a collection.</summary>
		/// <returns>An <see cref="T:System.Collections.IEnumerator" /> that can be used to iterate through the collection.</returns>
		IEnumerator IEnumerable.GetEnumerator()
		{
			return GetEnumerator();
		}

		/// <summary>Copies the <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" /> elements to an existing one-dimensional <see cref="T:System.Array" />, starting at the specified array index.</summary>
		/// <param name="array">The one-dimensional <see cref="T:System.Array" /> that is the destination of the elements copied from <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" />. The <see cref="T:System.Array" /> must have zero-based indexing.</param>
		/// <param name="index">The zero-based index in <paramref name="array" /> at which copying begins.</param>
		/// <exception cref="T:System.ArgumentNullException">
		///   <paramref name="array" /> is null. </exception>
		/// <exception cref="T:System.ArgumentOutOfRangeException">
		///   <paramref name="index" /> is less than zero.</exception>
		/// <exception cref="T:System.ArgumentException">The number of elements in the source <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" /> is greater than the available space from <paramref name="index" /> to the end of the destination <paramref name="array" />.</exception>
		public void CopyTo(TKey[] array, int index)
		{
			dictionary.CopyToCheck(array, index);
			dictionary.Do_CopyTo(array, index, Dictionary<TKey, TValue>.pick_key);
		}

		/// <summary>Returns an enumerator that iterates through the <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" />.</summary>
		/// <returns>A <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection.Enumerator" /> for the <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" />.</returns>
		public Enumerator GetEnumerator()
		{
			return new Enumerator(dictionary);
		}
	}

	/// <summary>Represents the collection of values in a <see cref="T:System.Collections.Generic.Dictionary`2" />. This class cannot be inherited. </summary>
	[Serializable]
	[DebuggerTypeProxy(typeof(CollectionDebuggerView<, >))]
	[DebuggerDisplay("Count={Count}")]
	public sealed class ValueCollection : IEnumerable, ICollection, ICollection<TValue>, IEnumerable<TValue>
	{
		/// <summary>Enumerates the elements of a <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" />.</summary>
		[Serializable]
		public struct Enumerator : IEnumerator, IDisposable, IEnumerator<TValue>
		{
			private Dictionary<TKey, TValue>.Enumerator host_enumerator;

			/// <summary>Gets the element at the current position of the enumerator.</summary>
			/// <returns>The element in the collection at the current position of the enumerator.</returns>
			/// <exception cref="T:System.InvalidOperationException">The enumerator is positioned before the first element of the collection or after the last element. </exception>
			object IEnumerator.Current => host_enumerator.CurrentValue;

			/// <summary>Gets the element at the current position of the enumerator.</summary>
			/// <returns>The element in the <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" /> at the current position of the enumerator.</returns>
			public TValue Current => host_enumerator.current.Value;

			internal Enumerator(Dictionary<TKey, TValue> host)
			{
				host_enumerator = host.GetEnumerator();
			}

			/// <summary>Sets the enumerator to its initial position, which is before the first element in the collection.</summary>
			/// <exception cref="T:System.InvalidOperationException">The collection was modified after the enumerator was created. </exception>
			void IEnumerator.Reset()
			{
				host_enumerator.Reset();
			}

			/// <summary>Releases all resources used by the <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection.Enumerator" />.</summary>
			public void Dispose()
			{
				host_enumerator.Dispose();
			}

			/// <summary>Advances the enumerator to the next element of the <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" />.</summary>
			/// <returns>true if the enumerator was successfully advanced to the next element; false if the enumerator has passed the end of the collection.</returns>
			/// <exception cref="T:System.InvalidOperationException">The collection was modified after the enumerator was created. </exception>
			public bool MoveNext()
			{
				return host_enumerator.MoveNext();
			}
		}

		private Dictionary<TKey, TValue> dictionary;

		bool ICollection<TValue>.IsReadOnly => true;

		/// <summary>Gets a value indicating whether access to the <see cref="T:System.Collections.ICollection" /> is synchronized (thread safe).</summary>
		/// <returns>true if access to the <see cref="T:System.Collections.ICollection" /> is synchronized (thread safe); otherwise, false.  In the default implementation of <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" />, this property always returns false.</returns>
		bool ICollection.IsSynchronized => false;

		/// <summary>Gets an object that can be used to synchronize access to the <see cref="T:System.Collections.ICollection" />.</summary>
		/// <returns>An object that can be used to synchronize access to the <see cref="T:System.Collections.ICollection" />.  In the default implementation of <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" />, this property always returns the current instance.</returns>
		object ICollection.SyncRoot => ((ICollection)dictionary).SyncRoot;

		/// <summary>Gets the number of elements contained in the <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" />.</summary>
		/// <returns>The number of elements contained in the <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" />.</returns>
		public int Count => dictionary.Count;

		/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" /> class that reflects the values in the specified <see cref="T:System.Collections.Generic.Dictionary`2" />.</summary>
		/// <param name="dictionary">The <see cref="T:System.Collections.Generic.Dictionary`2" /> whose values are reflected in the new <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" />.</param>
		/// <exception cref="T:System.ArgumentNullException">
		///   <paramref name="dictionary" /> is null.</exception>
		public ValueCollection(Dictionary<TKey, TValue> dictionary)
		{
			if (dictionary == null)
			{
				throw new ArgumentNullException("dictionary");
			}
			this.dictionary = dictionary;
		}

		void ICollection<TValue>.Add(TValue item)
		{
			throw new NotSupportedException("this is a read-only collection");
		}

		void ICollection<TValue>.Clear()
		{
			throw new NotSupportedException("this is a read-only collection");
		}

		bool ICollection<TValue>.Contains(TValue item)
		{
			return dictionary.ContainsValue(item);
		}

		bool ICollection<TValue>.Remove(TValue item)
		{
			throw new NotSupportedException("this is a read-only collection");
		}

		IEnumerator<TValue> IEnumerable<TValue>.GetEnumerator()
		{
			return GetEnumerator();
		}

		/// <summary>Copies the elements of the <see cref="T:System.Collections.ICollection" /> to an <see cref="T:System.Array" />, starting at a particular <see cref="T:System.Array" /> index.</summary>
		/// <param name="array">The one-dimensional <see cref="T:System.Array" /> that is the destination of the elements copied from <see cref="T:System.Collections.ICollection" />. The <see cref="T:System.Array" /> must have zero-based indexing.</param>
		/// <param name="index">The zero-based index in <paramref name="array" /> at which copying begins.</param>
		/// <exception cref="T:System.ArgumentNullException">
		///   <paramref name="array" /> is null.</exception>
		/// <exception cref="T:System.ArgumentOutOfRangeException">
		///   <paramref name="index" /> is less than zero.</exception>
		/// <exception cref="T:System.ArgumentException">
		///   <paramref name="array" /> is multidimensional.-or-<paramref name="array" /> does not have zero-based indexing.-or-The number of elements in the source <see cref="T:System.Collections.ICollection" /> is greater than the available space from <paramref name="index" /> to the end of the destination <paramref name="array" />.-or-The type of the source <see cref="T:System.Collections.ICollection" /> cannot be cast automatically to the type of the destination <paramref name="array" />.</exception>
		void ICollection.CopyTo(Array array, int index)
		{
			if (array is TValue[] array2)
			{
				CopyTo(array2, index);
				return;
			}
			dictionary.CopyToCheck(array, index);
			dictionary.Do_ICollectionCopyTo(array, index, Dictionary<TKey, TValue>.pick_value);
		}

		/// <summary>Returns an enumerator that iterates through a collection.</summary>
		/// <returns>An <see cref="T:System.Collections.IEnumerator" /> that can be used to iterate through the collection.</returns>
		IEnumerator IEnumerable.GetEnumerator()
		{
			return GetEnumerator();
		}

		/// <summary>Copies the <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" /> elements to an existing one-dimensional <see cref="T:System.Array" />, starting at the specified array index.</summary>
		/// <param name="array">The one-dimensional <see cref="T:System.Array" /> that is the destination of the elements copied from <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" />. The <see cref="T:System.Array" /> must have zero-based indexing.</param>
		/// <param name="index">The zero-based index in <paramref name="array" /> at which copying begins.</param>
		/// <exception cref="T:System.ArgumentNullException">
		///   <paramref name="array" /> is null.</exception>
		/// <exception cref="T:System.ArgumentOutOfRangeException">
		///   <paramref name="index" /> is less than zero.</exception>
		/// <exception cref="T:System.ArgumentException">The number of elements in the source <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" /> is greater than the available space from <paramref name="index" /> to the end of the destination <paramref name="array" />.</exception>
		public void CopyTo(TValue[] array, int index)
		{
			dictionary.CopyToCheck(array, index);
			dictionary.Do_CopyTo(array, index, Dictionary<TKey, TValue>.pick_value);
		}

		/// <summary>Returns an enumerator that iterates through the <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" />.</summary>
		/// <returns>A <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection.Enumerator" /> for the <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" />.</returns>
		public Enumerator GetEnumerator()
		{
			return new Enumerator(dictionary);
		}
	}

	private delegate TRet Transform<TRet>(TKey key, TValue value);

	private const int INITIAL_SIZE = 10;

	private const float DEFAULT_LOAD_FACTOR = 0.9f;

	private const int NO_SLOT = -1;

	private const int HASH_FLAG = int.MinValue;

	private int[] table;

	private Link[] linkSlots;

	private TKey[] keySlots;

	private TValue[] valueSlots;

	private int touchedSlots;

	private int emptySlot;

	private int count;

	private int threshold;

	private IEqualityComparer<TKey> hcp;

	private SerializationInfo serialization_info;

	private int generation;

	ICollection<TKey> IDictionary<TKey, TValue>.Keys => Keys;

	ICollection<TValue> IDictionary<TKey, TValue>.Values => Values;

	/// <summary>Gets an <see cref="T:System.Collections.ICollection" /> containing the keys of the <see cref="T:System.Collections.IDictionary" />.</summary>
	/// <returns>An <see cref="T:System.Collections.ICollection" /> containing the keys of the <see cref="T:System.Collections.IDictionary" />.</returns>
	ICollection IDictionary.Keys => Keys;

	/// <summary>Gets an <see cref="T:System.Collections.ICollection" /> containing the values in the <see cref="T:System.Collections.IDictionary" />.</summary>
	/// <returns>An <see cref="T:System.Collections.ICollection" /> containing the values in the <see cref="T:System.Collections.IDictionary" />.</returns>
	ICollection IDictionary.Values => Values;

	/// <summary>Gets a value indicating whether the <see cref="T:System.Collections.IDictionary" /> has a fixed size.</summary>
	/// <returns>true if the <see cref="T:System.Collections.IDictionary" /> has a fixed size; otherwise, false.  In the default implementation of <see cref="T:System.Collections.Generic.Dictionary`2" />, this property always returns false.</returns>
	bool IDictionary.IsFixedSize => false;

	/// <summary>Gets a value indicating whether the <see cref="T:System.Collections.IDictionary" /> is read-only.</summary>
	/// <returns>true if the <see cref="T:System.Collections.IDictionary" /> is read-only; otherwise, false.  In the default implementation of <see cref="T:System.Collections.Generic.Dictionary`2" />, this property always returns false.</returns>
	bool IDictionary.IsReadOnly => false;

	/// <summary>Gets or sets the value with the specified key.</summary>
	/// <returns>The value associated with the specified key, or null if <paramref name="key" /> is not in the dictionary or <paramref name="key" /> is of a type that is not assignable to the key type <paramref name="TKey" /> of the <see cref="T:System.Collections.Generic.Dictionary`2" />.</returns>
	/// <param name="key">The key of the value to get.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	/// <exception cref="T:System.ArgumentException">A value is being assigned, and <paramref name="key" /> is of a type that is not assignable to the key type <paramref name="TKey" /> of the <see cref="T:System.Collections.Generic.Dictionary`2" />.-or-A value is being assigned, and <paramref name="value" /> is of a type that is not assignable to the value type <paramref name="TValue" /> of the <see cref="T:System.Collections.Generic.Dictionary`2" />.</exception>
	object IDictionary.this[object key]
	{
		get
		{
			if (key is TKey && ContainsKey((TKey)key))
			{
				return this[ToTKey(key)];
			}
			return null;
		}
		set
		{
			this[ToTKey(key)] = ToTValue(value);
		}
	}

	/// <summary>Gets a value indicating whether access to the <see cref="T:System.Collections.ICollection" /> is synchronized (thread safe).</summary>
	/// <returns>true if access to the <see cref="T:System.Collections.ICollection" /> is synchronized (thread safe); otherwise, false.  In the default implementation of <see cref="T:System.Collections.Generic.Dictionary`2" />, this property always returns false.</returns>
	bool ICollection.IsSynchronized => false;

	/// <summary>Gets an object that can be used to synchronize access to the <see cref="T:System.Collections.ICollection" />.</summary>
	/// <returns>An object that can be used to synchronize access to the <see cref="T:System.Collections.ICollection" />. </returns>
	object ICollection.SyncRoot => this;

	bool ICollection<KeyValuePair<TKey, TValue>>.IsReadOnly => false;

	/// <summary>Gets the number of key/value pairs contained in the <see cref="T:System.Collections.Generic.Dictionary`2" />.</summary>
	/// <returns>The number of key/value pairs contained in the <see cref="T:System.Collections.Generic.Dictionary`2" />.</returns>
	public int Count => count;

	/// <summary>Gets or sets the value associated with the specified key.</summary>
	/// <returns>The value associated with the specified key. If the specified key is not found, a get operation throws a <see cref="T:System.Collections.Generic.KeyNotFoundException" />, and a set operation creates a new element with the specified key.</returns>
	/// <param name="key">The key of the value to get or set.</param>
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
			int num = hcp.GetHashCode(key) | int.MinValue;
			for (int num2 = table[(num & 0x7FFFFFFF) % table.Length] - 1; num2 != -1; num2 = linkSlots[num2].Next)
			{
				if (linkSlots[num2].HashCode == num && hcp.Equals(keySlots[num2], key))
				{
					return valueSlots[num2];
				}
			}
			throw new KeyNotFoundException();
		}
		set
		{
			if (key == null)
			{
				throw new ArgumentNullException("key");
			}
			int num = hcp.GetHashCode(key) | int.MinValue;
			int num2 = (num & 0x7FFFFFFF) % table.Length;
			int num3 = table[num2] - 1;
			int num4 = -1;
			if (num3 != -1)
			{
				while (linkSlots[num3].HashCode != num || !hcp.Equals(keySlots[num3], key))
				{
					num4 = num3;
					num3 = linkSlots[num3].Next;
					if (num3 == -1)
					{
						break;
					}
				}
			}
			if (num3 == -1)
			{
				if (++count > threshold)
				{
					Resize();
					num2 = (num & 0x7FFFFFFF) % table.Length;
				}
				num3 = emptySlot;
				if (num3 == -1)
				{
					num3 = touchedSlots++;
				}
				else
				{
					emptySlot = linkSlots[num3].Next;
				}
				linkSlots[num3].Next = table[num2] - 1;
				table[num2] = num3 + 1;
				linkSlots[num3].HashCode = num;
				keySlots[num3] = key;
			}
			else if (num4 != -1)
			{
				linkSlots[num4].Next = linkSlots[num3].Next;
				linkSlots[num3].Next = table[num2] - 1;
				table[num2] = num3 + 1;
			}
			valueSlots[num3] = value;
			generation++;
		}
	}

	/// <summary>Gets the <see cref="T:System.Collections.Generic.IEqualityComparer`1" /> that is used to determine equality of keys for the dictionary. </summary>
	/// <returns>The <see cref="T:System.Collections.Generic.IEqualityComparer`1" /> generic interface implementation that is used to determine equality of keys for the current <see cref="T:System.Collections.Generic.Dictionary`2" /> and to provide hash values for the keys.</returns>
	public IEqualityComparer<TKey> Comparer => hcp;

	/// <summary>Gets a collection containing the keys in the <see cref="T:System.Collections.Generic.Dictionary`2" />.</summary>
	/// <returns>A <see cref="T:System.Collections.Generic.Dictionary`2.KeyCollection" /> containing the keys in the <see cref="T:System.Collections.Generic.Dictionary`2" />.</returns>
	public KeyCollection Keys => new KeyCollection(this);

	/// <summary>Gets a collection containing the values in the <see cref="T:System.Collections.Generic.Dictionary`2" />.</summary>
	/// <returns>A <see cref="T:System.Collections.Generic.Dictionary`2.ValueCollection" /> containing the values in the <see cref="T:System.Collections.Generic.Dictionary`2" />.</returns>
	public ValueCollection Values => new ValueCollection(this);

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.Dictionary`2" /> class that is empty, has the default initial capacity, and uses the default equality comparer for the key type.</summary>
	public Dictionary()
	{
		Init(10, null);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.Dictionary`2" /> class that is empty, has the default initial capacity, and uses the specified <see cref="T:System.Collections.Generic.IEqualityComparer`1" />.</summary>
	/// <param name="comparer">The <see cref="T:System.Collections.Generic.IEqualityComparer`1" /> implementation to use when comparing keys, or null to use the default <see cref="T:System.Collections.Generic.EqualityComparer`1" /> for the type of the key.</param>
	public Dictionary(IEqualityComparer<TKey> comparer)
	{
		Init(10, comparer);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.Dictionary`2" /> class that contains elements copied from the specified <see cref="T:System.Collections.Generic.IDictionary`2" /> and uses the default equality comparer for the key type.</summary>
	/// <param name="dictionary">The <see cref="T:System.Collections.Generic.IDictionary`2" /> whose elements are copied to the new <see cref="T:System.Collections.Generic.Dictionary`2" />.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="dictionary" /> is null.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="dictionary" /> contains one or more duplicate keys.</exception>
	public Dictionary(IDictionary<TKey, TValue> dictionary)
		: this(dictionary, (IEqualityComparer<TKey>)null)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.Dictionary`2" /> class that is empty, has the specified initial capacity, and uses the default equality comparer for the key type.</summary>
	/// <param name="capacity">The initial number of elements that the <see cref="T:System.Collections.Generic.Dictionary`2" /> can contain.</param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="capacity" /> is less than 0.</exception>
	public Dictionary(int capacity)
	{
		Init(capacity, null);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.Dictionary`2" /> class that contains elements copied from the specified <see cref="T:System.Collections.Generic.IDictionary`2" /> and uses the specified <see cref="T:System.Collections.Generic.IEqualityComparer`1" />.</summary>
	/// <param name="dictionary">The <see cref="T:System.Collections.Generic.IDictionary`2" /> whose elements are copied to the new <see cref="T:System.Collections.Generic.Dictionary`2" />.</param>
	/// <param name="comparer">The <see cref="T:System.Collections.Generic.IEqualityComparer`1" /> implementation to use when comparing keys, or null to use the default <see cref="T:System.Collections.Generic.EqualityComparer`1" /> for the type of the key.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="dictionary" /> is null.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="dictionary" /> contains one or more duplicate keys.</exception>
	public Dictionary(IDictionary<TKey, TValue> dictionary, IEqualityComparer<TKey> comparer)
	{
		if (dictionary == null)
		{
			throw new ArgumentNullException("dictionary");
		}
		int capacity = dictionary.Count;
		Init(capacity, comparer);
		foreach (KeyValuePair<TKey, TValue> item in dictionary)
		{
			Add(item.Key, item.Value);
		}
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.Dictionary`2" /> class that is empty, has the specified initial capacity, and uses the specified <see cref="T:System.Collections.Generic.IEqualityComparer`1" />.</summary>
	/// <param name="capacity">The initial number of elements that the <see cref="T:System.Collections.Generic.Dictionary`2" /> can contain.</param>
	/// <param name="comparer">The <see cref="T:System.Collections.Generic.IEqualityComparer`1" /> implementation to use when comparing keys, or null to use the default <see cref="T:System.Collections.Generic.EqualityComparer`1" /> for the type of the key.</param>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="capacity" /> is less than 0.</exception>
	public Dictionary(int capacity, IEqualityComparer<TKey> comparer)
	{
		Init(capacity, comparer);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.Generic.Dictionary`2" /> class with serialized data.</summary>
	/// <param name="info">A <see cref="T:System.Runtime.Serialization.SerializationInfo" /> object containing the information required to serialize the <see cref="T:System.Collections.Generic.Dictionary`2" />.</param>
	/// <param name="context">A <see cref="T:System.Runtime.Serialization.StreamingContext" /> structure containing the source and destination of the serialized stream associated with the <see cref="T:System.Collections.Generic.Dictionary`2" />.</param>
	protected Dictionary(SerializationInfo info, StreamingContext context)
	{
		serialization_info = info;
	}

	/// <summary>Adds the specified key and value to the dictionary.</summary>
	/// <param name="key">The object to use as the key.</param>
	/// <param name="value">The object to use as the value.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="key" /> is of a type that is not assignable to the key type <paramref name="TKey" /> of the <see cref="T:System.Collections.Generic.Dictionary`2" />.-or-<paramref name="value" /> is of a type that is not assignable to <paramref name="TValue" />, the type of values in the <see cref="T:System.Collections.Generic.Dictionary`2" />.-or-A value with the same key already exists in the <see cref="T:System.Collections.Generic.Dictionary`2" />.</exception>
	void IDictionary.Add(object key, object value)
	{
		Add(ToTKey(key), ToTValue(value));
	}

	/// <summary>Determines whether the <see cref="T:System.Collections.IDictionary" /> contains an element with the specified key.</summary>
	/// <returns>true if the <see cref="T:System.Collections.IDictionary" /> contains an element with the specified key; otherwise, false.</returns>
	/// <param name="key">The key to locate in the <see cref="T:System.Collections.IDictionary" />.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	bool IDictionary.Contains(object key)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		if (key is TKey)
		{
			return ContainsKey((TKey)key);
		}
		return false;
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
			Remove((TKey)key);
		}
	}

	void ICollection<KeyValuePair<TKey, TValue>>.Add(KeyValuePair<TKey, TValue> keyValuePair)
	{
		Add(keyValuePair.Key, keyValuePair.Value);
	}

	bool ICollection<KeyValuePair<TKey, TValue>>.Contains(KeyValuePair<TKey, TValue> keyValuePair)
	{
		return ContainsKeyValuePair(keyValuePair);
	}

	void ICollection<KeyValuePair<TKey, TValue>>.CopyTo(KeyValuePair<TKey, TValue>[] array, int index)
	{
		CopyTo(array, index);
	}

	bool ICollection<KeyValuePair<TKey, TValue>>.Remove(KeyValuePair<TKey, TValue> keyValuePair)
	{
		if (!ContainsKeyValuePair(keyValuePair))
		{
			return false;
		}
		return Remove(keyValuePair.Key);
	}

	/// <summary>Copies the elements of the <see cref="T:System.Collections.Generic.ICollection`1" /> to an array, starting at the specified array index.</summary>
	/// <param name="array">The one-dimensional array that is the destination of the elements copied from <see cref="T:System.Collections.Generic.ICollection`1" />. The array must have zero-based indexing.</param>
	/// <param name="index">The zero-based index in <paramref name="array" /> at which copying begins.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="array" /> is null.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than 0.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="array" /> is multidimensional.-or-<paramref name="array" /> does not have zero-based indexing.-or-The number of elements in the source <see cref="T:System.Collections.Generic.ICollection`1" /> is greater than the available space from <paramref name="index" /> to the end of the destination <paramref name="array" />.-or-The type of the source <see cref="T:System.Collections.Generic.ICollection`1" /> cannot be cast automatically to the type of the destination <paramref name="array" />.</exception>
	void ICollection.CopyTo(Array array, int index)
	{
		if (array is KeyValuePair<TKey, TValue>[] array2)
		{
			CopyTo(array2, index);
			return;
		}
		CopyToCheck(array, index);
		if (array is DictionaryEntry[] array3)
		{
			Do_CopyTo(array3, index, (TKey key, TValue value) => new DictionaryEntry(key, value));
		}
		else
		{
			Do_ICollectionCopyTo(array, index, make_pair);
		}
	}

	/// <summary>Returns an enumerator that iterates through the collection.</summary>
	/// <returns>An <see cref="T:System.Collections.IEnumerator" /> that can be used to iterate through the collection.</returns>
	IEnumerator IEnumerable.GetEnumerator()
	{
		return new Enumerator(this);
	}

	IEnumerator<KeyValuePair<TKey, TValue>> IEnumerable<KeyValuePair<TKey, TValue>>.GetEnumerator()
	{
		return new Enumerator(this);
	}

	/// <summary>Returns an <see cref="T:System.Collections.IDictionaryEnumerator" /> for the <see cref="T:System.Collections.IDictionary" />.</summary>
	/// <returns>An <see cref="T:System.Collections.IDictionaryEnumerator" /> for the <see cref="T:System.Collections.IDictionary" />.</returns>
	IDictionaryEnumerator IDictionary.GetEnumerator()
	{
		return new ShimEnumerator(this);
	}

	private void Init(int capacity, IEqualityComparer<TKey> hcp)
	{
		if (capacity < 0)
		{
			throw new ArgumentOutOfRangeException("capacity");
		}
		object equalityComparer;
		if (hcp != null)
		{
			equalityComparer = hcp;
		}
		else
		{
			equalityComparer = EqualityComparer<TKey>.Default;
		}
		this.hcp = (IEqualityComparer<TKey>)equalityComparer;
		if (capacity == 0)
		{
			capacity = 10;
		}
		capacity = (int)((float)capacity / 0.9f) + 1;
		InitArrays(capacity);
		generation = 0;
	}

	private void InitArrays(int size)
	{
		table = new int[size];
		linkSlots = new Link[size];
		emptySlot = -1;
		keySlots = new TKey[size];
		valueSlots = new TValue[size];
		touchedSlots = 0;
		threshold = (int)((float)table.Length * 0.9f);
		if (threshold == 0 && table.Length > 0)
		{
			threshold = 1;
		}
	}

	private void CopyToCheck(Array array, int index)
	{
		if (array == null)
		{
			throw new ArgumentNullException("array");
		}
		if (index < 0)
		{
			throw new ArgumentOutOfRangeException("index");
		}
		if (index > array.Length)
		{
			throw new ArgumentException("index larger than largest valid index of array");
		}
		if (array.Length - index < Count)
		{
			throw new ArgumentException("Destination array cannot hold the requested elements!");
		}
	}

	private void Do_CopyTo<TRet, TElem>(TElem[] array, int index, Transform<TRet> transform) where TRet : TElem
	{
		for (int i = 0; i < touchedSlots; i++)
		{
			if ((linkSlots[i].HashCode & int.MinValue) != 0)
			{
				array[index++] = (TElem)(object)transform(keySlots[i], valueSlots[i]);
			}
		}
	}

	private static KeyValuePair<TKey, TValue> make_pair(TKey key, TValue value)
	{
		return new KeyValuePair<TKey, TValue>(key, value);
	}

	private static TKey pick_key(TKey key, TValue value)
	{
		return key;
	}

	private static TValue pick_value(TKey key, TValue value)
	{
		return value;
	}

	private void CopyTo(KeyValuePair<TKey, TValue>[] array, int index)
	{
		CopyToCheck(array, index);
		Do_CopyTo(array, index, make_pair);
	}

	private void Do_ICollectionCopyTo<TRet>(Array array, int index, Transform<TRet> transform)
	{
		Type typeFromHandle = typeof(TRet);
		Type elementType = array.GetType().GetElementType();
		try
		{
			if ((typeFromHandle.IsPrimitive || elementType.IsPrimitive) && !elementType.IsAssignableFrom(typeFromHandle))
			{
				throw new Exception();
			}
			Do_CopyTo((object[])array, index, transform);
		}
		catch (Exception innerException)
		{
			throw new ArgumentException("Cannot copy source collection elements to destination array", "array", innerException);
		}
	}

	private void Resize()
	{
		int num = Hashtable.ToPrime((table.Length << 1) | 1);
		int[] array = new int[num];
		Link[] array2 = new Link[num];
		for (int i = 0; i < table.Length; i++)
		{
			for (int num2 = table[i] - 1; num2 != -1; num2 = linkSlots[num2].Next)
			{
				int num3 = ((array2[num2].HashCode = hcp.GetHashCode(keySlots[num2]) | int.MinValue) & 0x7FFFFFFF) % num;
				array2[num2].Next = array[num3] - 1;
				array[num3] = num2 + 1;
			}
		}
		table = array;
		linkSlots = array2;
		TKey[] destinationArray = new TKey[num];
		TValue[] destinationArray2 = new TValue[num];
		Array.Copy(keySlots, 0, destinationArray, 0, touchedSlots);
		Array.Copy(valueSlots, 0, destinationArray2, 0, touchedSlots);
		keySlots = destinationArray;
		valueSlots = destinationArray2;
		threshold = (int)((float)num * 0.9f);
	}

	/// <summary>Adds the specified key and value to the dictionary.</summary>
	/// <param name="key">The key of the element to add.</param>
	/// <param name="value">The value of the element to add. The value can be null for reference types.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	/// <exception cref="T:System.ArgumentException">An element with the same key already exists in the <see cref="T:System.Collections.Generic.Dictionary`2" />.</exception>
	public void Add(TKey key, TValue value)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		int num = hcp.GetHashCode(key) | int.MinValue;
		int num2 = (num & 0x7FFFFFFF) % table.Length;
		int num3;
		for (num3 = table[num2] - 1; num3 != -1; num3 = linkSlots[num3].Next)
		{
			if (linkSlots[num3].HashCode == num && hcp.Equals(keySlots[num3], key))
			{
				throw new ArgumentException("An element with the same key already exists in the dictionary.");
			}
		}
		if (++count > threshold)
		{
			Resize();
			num2 = (num & 0x7FFFFFFF) % table.Length;
		}
		num3 = emptySlot;
		if (num3 == -1)
		{
			num3 = touchedSlots++;
		}
		else
		{
			emptySlot = linkSlots[num3].Next;
		}
		linkSlots[num3].HashCode = num;
		linkSlots[num3].Next = table[num2] - 1;
		table[num2] = num3 + 1;
		keySlots[num3] = key;
		valueSlots[num3] = value;
		generation++;
	}

	/// <summary>Removes all keys and values from the <see cref="T:System.Collections.Generic.Dictionary`2" />.</summary>
	public void Clear()
	{
		count = 0;
		Array.Clear(table, 0, table.Length);
		Array.Clear(keySlots, 0, keySlots.Length);
		Array.Clear(valueSlots, 0, valueSlots.Length);
		Array.Clear(linkSlots, 0, linkSlots.Length);
		emptySlot = -1;
		touchedSlots = 0;
		generation++;
	}

	/// <summary>Determines whether the <see cref="T:System.Collections.Generic.Dictionary`2" /> contains the specified key.</summary>
	/// <returns>true if the <see cref="T:System.Collections.Generic.Dictionary`2" /> contains an element with the specified key; otherwise, false.</returns>
	/// <param name="key">The key to locate in the <see cref="T:System.Collections.Generic.Dictionary`2" />.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	public bool ContainsKey(TKey key)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		int num = hcp.GetHashCode(key) | int.MinValue;
		for (int num2 = table[(num & 0x7FFFFFFF) % table.Length] - 1; num2 != -1; num2 = linkSlots[num2].Next)
		{
			if (linkSlots[num2].HashCode == num && hcp.Equals(keySlots[num2], key))
			{
				return true;
			}
		}
		return false;
	}

	/// <summary>Determines whether the <see cref="T:System.Collections.Generic.Dictionary`2" /> contains a specific value.</summary>
	/// <returns>true if the <see cref="T:System.Collections.Generic.Dictionary`2" /> contains an element with the specified value; otherwise, false.</returns>
	/// <param name="value">The value to locate in the <see cref="T:System.Collections.Generic.Dictionary`2" />. The value can be null for reference types.</param>
	public bool ContainsValue(TValue value)
	{
		IEqualityComparer<TValue> equalityComparer = EqualityComparer<TValue>.Default;
		for (int i = 0; i < table.Length; i++)
		{
			for (int num = table[i] - 1; num != -1; num = linkSlots[num].Next)
			{
				if (equalityComparer.Equals(valueSlots[num], value))
				{
					return true;
				}
			}
		}
		return false;
	}

	/// <summary>Implements the <see cref="T:System.Runtime.Serialization.ISerializable" /> interface and returns the data needed to serialize the <see cref="T:System.Collections.Generic.Dictionary`2" /> instance.</summary>
	/// <param name="info">A <see cref="T:System.Runtime.Serialization.SerializationInfo" /> object that contains the information required to serialize the <see cref="T:System.Collections.Generic.Dictionary`2" /> instance.</param>
	/// <param name="context">A <see cref="T:System.Runtime.Serialization.StreamingContext" /> structure that contains the source and destination of the serialized stream associated with the <see cref="T:System.Collections.Generic.Dictionary`2" /> instance.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="info" /> is null.</exception>
	public virtual void GetObjectData(SerializationInfo info, StreamingContext context)
	{
		if (info == null)
		{
			throw new ArgumentNullException("info");
		}
		info.AddValue("Version", generation);
		info.AddValue("Comparer", hcp);
		KeyValuePair<TKey, TValue>[] array = null;
		if (count > 0)
		{
			array = new KeyValuePair<TKey, TValue>[count];
			CopyTo(array, 0);
		}
		info.AddValue("HashSize", table.Length);
		info.AddValue("KeyValuePairs", array);
	}

	/// <summary>Implements the <see cref="T:System.Runtime.Serialization.ISerializable" /> interface and raises the deserialization event when the deserialization is complete.</summary>
	/// <param name="sender">The source of the deserialization event.</param>
	/// <exception cref="T:System.Runtime.Serialization.SerializationException">The <see cref="T:System.Runtime.Serialization.SerializationInfo" /> object associated with the current <see cref="T:System.Collections.Generic.Dictionary`2" /> instance is invalid.</exception>
	public virtual void OnDeserialization(object sender)
	{
		if (serialization_info == null)
		{
			return;
		}
		generation = serialization_info.GetInt32("Version");
		hcp = (IEqualityComparer<TKey>)serialization_info.GetValue("Comparer", typeof(IEqualityComparer<TKey>));
		int num = serialization_info.GetInt32("HashSize");
		KeyValuePair<TKey, TValue>[] array = (KeyValuePair<TKey, TValue>[])serialization_info.GetValue("KeyValuePairs", typeof(KeyValuePair<TKey, TValue>[]));
		if (num < 10)
		{
			num = 10;
		}
		InitArrays(num);
		count = 0;
		if (array != null)
		{
			for (int i = 0; i < array.Length; i++)
			{
				Add(array[i].Key, array[i].Value);
			}
		}
		generation++;
		serialization_info = null;
	}

	/// <summary>Removes the value with the specified key from the <see cref="T:System.Collections.Generic.Dictionary`2" />.</summary>
	/// <returns>true if the element is successfully found and removed; otherwise, false.  This method returns false if <paramref name="key" /> is not found in the <see cref="T:System.Collections.Generic.Dictionary`2" />.</returns>
	/// <param name="key">The key of the element to remove.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	public bool Remove(TKey key)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		int num = hcp.GetHashCode(key) | int.MinValue;
		int num2 = (num & 0x7FFFFFFF) % table.Length;
		int num3 = table[num2] - 1;
		if (num3 == -1)
		{
			return false;
		}
		int num4 = -1;
		while (linkSlots[num3].HashCode != num || !hcp.Equals(keySlots[num3], key))
		{
			num4 = num3;
			num3 = linkSlots[num3].Next;
			if (num3 == -1)
			{
				break;
			}
		}
		if (num3 == -1)
		{
			return false;
		}
		count--;
		if (num4 == -1)
		{
			table[num2] = linkSlots[num3].Next + 1;
		}
		else
		{
			linkSlots[num4].Next = linkSlots[num3].Next;
		}
		linkSlots[num3].Next = emptySlot;
		emptySlot = num3;
		linkSlots[num3].HashCode = 0;
		keySlots[num3] = default;
		valueSlots[num3] = default;
		generation++;
		return true;
	}

	/// <summary>Gets the value associated with the specified key.</summary>
	/// <returns>true if the <see cref="T:System.Collections.Generic.Dictionary`2" /> contains an element with the specified key; otherwise, false.</returns>
	/// <param name="key">The key of the value to get.</param>
	/// <param name="value">When this method returns, contains the value associated with the specified key, if the key is found; otherwise, the default value for the type of the <paramref name="value" /> parameter. This parameter is passed uninitialized.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null.</exception>
	public bool TryGetValue(TKey key, out TValue value)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		int num = hcp.GetHashCode(key) | int.MinValue;
		for (int num2 = table[(num & 0x7FFFFFFF) % table.Length] - 1; num2 != -1; num2 = linkSlots[num2].Next)
		{
			if (linkSlots[num2].HashCode == num && hcp.Equals(keySlots[num2], key))
			{
				value = valueSlots[num2];
				return true;
			}
		}
		value = default;
		return false;
	}

	private TKey ToTKey(object key)
	{
		if (key == null)
		{
			throw new ArgumentNullException("key");
		}
		if (!(key is TKey))
		{
			throw new ArgumentException("not of type: " + typeof(TKey).ToString(), "key");
		}
		return (TKey)key;
	}

	private TValue ToTValue(object value)
	{
		if (value == null && !typeof(TValue).IsValueType)
		{
			return default;
		}
		if (!(value is TValue))
		{
			throw new ArgumentException("not of type: " + typeof(TValue).ToString(), "value");
		}
		return (TValue)value;
	}

	private bool ContainsKeyValuePair(KeyValuePair<TKey, TValue> pair)
	{
		if (!TryGetValue(pair.Key, out var value))
		{
			return false;
		}
		return EqualityComparer<TValue>.Default.Equals(pair.Value, value);
	}

	/// <summary>Returns an enumerator that iterates through the <see cref="T:System.Collections.Generic.Dictionary`2" />.</summary>
	/// <returns>A <see cref="T:System.Collections.Generic.Dictionary`2.Enumerator" /> structure for the <see cref="T:System.Collections.Generic.Dictionary`2" />.</returns>
	public Enumerator GetEnumerator()
	{
		return new Enumerator(this);
	}
}
