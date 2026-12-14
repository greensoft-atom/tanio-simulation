using System.Runtime.InteropServices;

namespace System.Collections;

/// <summary>Provides the abstract base class for a strongly typed collection of key/value pairs.</summary>
/// <filterpriority>2</filterpriority>
[Serializable]
[ComVisible(true)]
public abstract class DictionaryBase : IEnumerable, ICollection, IDictionary
{
	private Hashtable hashtable;

	/// <summary>Gets a value indicating whether a <see cref="T:System.Collections.DictionaryBase" /> object has a fixed size.</summary>
	/// <returns>true if the <see cref="T:System.Collections.DictionaryBase" /> object has a fixed size; otherwise, false. The default is false.</returns>
	bool IDictionary.IsFixedSize => false;

	/// <summary>Gets a value indicating whether a <see cref="T:System.Collections.DictionaryBase" /> object is read-only.</summary>
	/// <returns>true if the <see cref="T:System.Collections.DictionaryBase" /> object is read-only; otherwise, false. The default is false.</returns>
	bool IDictionary.IsReadOnly => false;

	/// <summary>Gets or sets the value associated with the specified key.</summary>
	/// <returns>The value associated with the specified key. If the specified key is not found, attempting to get it returns null, and attempting to set it creates a new element using the specified key.</returns>
	/// <param name="key">The key whose value to get or set.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null. </exception>
	/// <exception cref="T:System.NotSupportedException">The property is set and the <see cref="T:System.Collections.DictionaryBase" /> is read-only.-or- The property is set, <paramref name="key" /> does not exist in the collection, and the <see cref="T:System.Collections.DictionaryBase" /> has a fixed size. </exception>
	object IDictionary.this[object key]
	{
		get
		{
			object obj = hashtable[key];
			OnGet(key, obj);
			return obj;
		}
		set
		{
			OnValidate(key, value);
			object obj = hashtable[key];
			OnSet(key, obj, value);
			hashtable[key] = value;
			try
			{
				OnSetComplete(key, obj, value);
			}
			catch
			{
				hashtable[key] = obj;
				throw;
			}
		}
	}

	/// <summary>Gets an <see cref="T:System.Collections.ICollection" /> object containing the keys in the <see cref="T:System.Collections.DictionaryBase" /> object.</summary>
	/// <returns>An <see cref="T:System.Collections.ICollection" /> object containing the keys in the <see cref="T:System.Collections.DictionaryBase" /> object.</returns>
	ICollection IDictionary.Keys => hashtable.Keys;

	/// <summary>Gets an <see cref="T:System.Collections.ICollection" /> object containing the values in the <see cref="T:System.Collections.DictionaryBase" /> object.</summary>
	/// <returns>An <see cref="T:System.Collections.ICollection" /> object containing the values in the <see cref="T:System.Collections.DictionaryBase" /> object.</returns>
	ICollection IDictionary.Values => hashtable.Values;

	/// <summary>Gets a value indicating whether access to a <see cref="T:System.Collections.DictionaryBase" /> object is synchronized (thread safe).</summary>
	/// <returns>true if access to the <see cref="T:System.Collections.DictionaryBase" /> object is synchronized (thread safe); otherwise, false. The default is false.</returns>
	bool ICollection.IsSynchronized => hashtable.IsSynchronized;

	/// <summary>Gets an object that can be used to synchronize access to a <see cref="T:System.Collections.DictionaryBase" /> object.</summary>
	/// <returns>An object that can be used to synchronize access to the <see cref="T:System.Collections.DictionaryBase" /> object.</returns>
	object ICollection.SyncRoot => hashtable.SyncRoot;

	/// <summary>Gets the number of elements contained in the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <returns>The number of elements contained in the <see cref="T:System.Collections.DictionaryBase" /> instance.</returns>
	/// <filterpriority>2</filterpriority>
	public int Count => hashtable.Count;

	/// <summary>Gets the list of elements contained in the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <returns>An <see cref="T:System.Collections.IDictionary" /> representing the <see cref="T:System.Collections.DictionaryBase" /> instance itself.</returns>
	protected IDictionary Dictionary => this;

	/// <summary>Gets the list of elements contained in the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <returns>A <see cref="T:System.Collections.Hashtable" /> representing the <see cref="T:System.Collections.DictionaryBase" /> instance itself.</returns>
	protected Hashtable InnerHashtable => hashtable;

	/// <summary>Initializes a new instance of the <see cref="T:System.Collections.DictionaryBase" /> class.</summary>
	protected DictionaryBase()
	{
		hashtable = new Hashtable();
	}

	/// <summary>Adds an element with the specified key and value into the <see cref="T:System.Collections.DictionaryBase" />.</summary>
	/// <param name="key">The key of the element to add.</param>
	/// <param name="value">The value of the element to add.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null. </exception>
	/// <exception cref="T:System.ArgumentException">An element with the same key already exists in the <see cref="T:System.Collections.DictionaryBase" />. </exception>
	/// <exception cref="T:System.NotSupportedException">The <see cref="T:System.Collections.DictionaryBase" /> is read-only.-or- The <see cref="T:System.Collections.DictionaryBase" /> has a fixed size. </exception>
	void IDictionary.Add(object key, object value)
	{
		OnValidate(key, value);
		OnInsert(key, value);
		hashtable.Add(key, value);
		try
		{
			OnInsertComplete(key, value);
		}
		catch
		{
			hashtable.Remove(key);
			throw;
		}
	}

	/// <summary>Removes the element with the specified key from the <see cref="T:System.Collections.DictionaryBase" />.</summary>
	/// <param name="key">The key of the element to remove.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null. </exception>
	/// <exception cref="T:System.NotSupportedException">The <see cref="T:System.Collections.DictionaryBase" /> is read-only.-or- The <see cref="T:System.Collections.DictionaryBase" /> has a fixed size. </exception>
	void IDictionary.Remove(object key)
	{
		if (!hashtable.Contains(key))
		{
			return;
		}
		object value = hashtable[key];
		OnValidate(key, value);
		OnRemove(key, value);
		hashtable.Remove(key);
		try
		{
			OnRemoveComplete(key, value);
		}
		catch
		{
			hashtable[key] = value;
			throw;
		}
	}

	/// <summary>Determines whether the <see cref="T:System.Collections.DictionaryBase" /> contains a specific key.</summary>
	/// <returns>true if the <see cref="T:System.Collections.DictionaryBase" /> contains an element with the specified key; otherwise, false.</returns>
	/// <param name="key">The key to locate in the <see cref="T:System.Collections.DictionaryBase" />.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="key" /> is null. </exception>
	bool IDictionary.Contains(object key)
	{
		return hashtable.Contains(key);
	}

	/// <summary>Returns an <see cref="T:System.Collections.IEnumerator" /> that iterates through the <see cref="T:System.Collections.DictionaryBase" />.</summary>
	/// <returns>An <see cref="T:System.Collections.IEnumerator" /> for the <see cref="T:System.Collections.DictionaryBase" />.</returns>
	IEnumerator IEnumerable.GetEnumerator()
	{
		return hashtable.GetEnumerator();
	}

	/// <summary>Clears the contents of the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <filterpriority>2</filterpriority>
	public void Clear()
	{
		OnClear();
		hashtable.Clear();
		OnClearComplete();
	}

	/// <summary>Copies the <see cref="T:System.Collections.DictionaryBase" /> elements to a one-dimensional <see cref="T:System.Array" /> at the specified index.</summary>
	/// <param name="array">The one-dimensional <see cref="T:System.Array" /> that is the destination of the <see cref="T:System.Collections.DictionaryEntry" /> objects copied from the <see cref="T:System.Collections.DictionaryBase" /> instance. The <see cref="T:System.Array" /> must have zero-based indexing. </param>
	/// <param name="index">The zero-based index in <paramref name="array" /> at which copying begins. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="array" /> is null. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> is less than zero. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="array" /> is multidimensional.-or- The number of elements in the source <see cref="T:System.Collections.DictionaryBase" /> is greater than the available space from <paramref name="index" /> to the end of the destination <paramref name="array" />. </exception>
	/// <exception cref="T:System.InvalidCastException">The type of the source <see cref="T:System.Collections.DictionaryBase" /> cannot be cast automatically to the type of the destination <paramref name="array" />. </exception>
	/// <filterpriority>2</filterpriority>
	public void CopyTo(Array array, int index)
	{
		if (array == null)
		{
			throw new ArgumentNullException("array");
		}
		if (index < 0)
		{
			throw new ArgumentOutOfRangeException("index must be possitive");
		}
		if (array.Rank > 1)
		{
			throw new ArgumentException("array is multidimensional");
		}
		int length = array.Length;
		if (index > length)
		{
			throw new ArgumentException("index is larger than array size");
		}
		if (index + Count > length)
		{
			throw new ArgumentException("Copy will overlflow array");
		}
		DoCopy(array, index);
	}

	private void DoCopy(Array array, int index)
	{
		foreach (DictionaryEntry item in hashtable)
		{
			array.SetValue(item, index++);
		}
	}

	/// <summary>Returns an <see cref="T:System.Collections.IDictionaryEnumerator" /> that iterates through the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <returns>An <see cref="T:System.Collections.IDictionaryEnumerator" /> for the <see cref="T:System.Collections.DictionaryBase" /> instance.</returns>
	/// <filterpriority>2</filterpriority>
	public IDictionaryEnumerator GetEnumerator()
	{
		return hashtable.GetEnumerator();
	}

	/// <summary>Performs additional custom processes before clearing the contents of the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	protected virtual void OnClear()
	{
	}

	/// <summary>Performs additional custom processes after clearing the contents of the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	protected virtual void OnClearComplete()
	{
	}

	/// <summary>Gets the element with the specified key and value in the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <returns>An <see cref="T:System.Object" /> containing the element with the specified key and value.</returns>
	/// <param name="key">The key of the element to get. </param>
	/// <param name="currentValue">The current value of the element associated with <paramref name="key" />. </param>
	protected virtual object OnGet(object key, object currentValue)
	{
		return currentValue;
	}

	/// <summary>Performs additional custom processes before inserting a new element into the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <param name="key">The key of the element to insert. </param>
	/// <param name="value">The value of the element to insert. </param>
	protected virtual void OnInsert(object key, object value)
	{
	}

	/// <summary>Performs additional custom processes after inserting a new element into the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <param name="key">The key of the element to insert. </param>
	/// <param name="value">The value of the element to insert. </param>
	protected virtual void OnInsertComplete(object key, object value)
	{
	}

	/// <summary>Performs additional custom processes before setting a value in the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <param name="key">The key of the element to locate. </param>
	/// <param name="oldValue">The old value of the element associated with <paramref name="key" />. </param>
	/// <param name="newValue">The new value of the element associated with <paramref name="key" />. </param>
	protected virtual void OnSet(object key, object oldValue, object newValue)
	{
	}

	/// <summary>Performs additional custom processes after setting a value in the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <param name="key">The key of the element to locate. </param>
	/// <param name="oldValue">The old value of the element associated with <paramref name="key" />. </param>
	/// <param name="newValue">The new value of the element associated with <paramref name="key" />. </param>
	protected virtual void OnSetComplete(object key, object oldValue, object newValue)
	{
	}

	/// <summary>Performs additional custom processes before removing an element from the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <param name="key">The key of the element to remove. </param>
	/// <param name="value">The value of the element to remove. </param>
	protected virtual void OnRemove(object key, object value)
	{
	}

	/// <summary>Performs additional custom processes after removing an element from the <see cref="T:System.Collections.DictionaryBase" /> instance.</summary>
	/// <param name="key">The key of the element to remove. </param>
	/// <param name="value">The value of the element to remove. </param>
	protected virtual void OnRemoveComplete(object key, object value)
	{
	}

	/// <summary>Performs additional custom processes when validating the element with the specified key and value.</summary>
	/// <param name="key">The key of the element to validate. </param>
	/// <param name="value">The value of the element to validate. </param>
	protected virtual void OnValidate(object key, object value)
	{
	}
}
