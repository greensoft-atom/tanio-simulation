using System.Collections;

namespace System.Security.Cryptography;

/// <summary>Represents a collection of <see cref="T:System.Security.Cryptography.Oid" /> objects. This class cannot be inherited.</summary>
public sealed class OidCollection : ICollection, IEnumerable
{
	private ArrayList _list;

	private bool _readOnly;

	/// <summary>Gets the number of <see cref="T:System.Security.Cryptography.Oid" /> objects in a collection. </summary>
	/// <returns>The number of <see cref="T:System.Security.Cryptography.Oid" /> objects in a collection.</returns>
	public int Count => _list.Count;

	/// <summary>Gets a value that indicates whether access to the <see cref="T:System.Security.Cryptography.OidCollection" /> object is thread safe.</summary>
	/// <returns>false in all cases.</returns>
	public bool IsSynchronized => _list.IsSynchronized;

	/// <summary>Gets an <see cref="T:System.Security.Cryptography.Oid" /> object from the <see cref="T:System.Security.Cryptography.OidCollection" /> object.</summary>
	/// <returns>An <see cref="T:System.Security.Cryptography.Oid" /> object.</returns>
	/// <param name="index">The location of the <see cref="T:System.Security.Cryptography.Oid" /> object in the collection.</param>
	public Oid this[int index] => (Oid)_list[index];

	/// <summary>Gets the first <see cref="T:System.Security.Cryptography.Oid" /> object that contains a value of the <see cref="P:System.Security.Cryptography.Oid.Value" /> property or a value of the <see cref="P:System.Security.Cryptography.Oid.FriendlyName" /> property that matches the specified string value from the <see cref="T:System.Security.Cryptography.OidCollection" /> object.</summary>
	/// <returns>An <see cref="T:System.Security.Cryptography.Oid" /> object.</returns>
	/// <param name="oid">A string that represents a <see cref="P:System.Security.Cryptography.Oid.Value" /> property or a <see cref="P:System.Security.Cryptography.Oid.FriendlyName" /> property.</param>
	public Oid this[string oid]
	{
		get
		{
			foreach (Oid item in _list)
			{
				if (item.Value == oid)
				{
					return item;
				}
			}
			return null;
		}
	}

	/// <summary>Gets an object that can be used to synchronize access to the <see cref="T:System.Security.Cryptography.OidCollection" /> object.</summary>
	/// <returns>An object that can be used to synchronize access to the <see cref="T:System.Security.Cryptography.OidCollection" /> object.</returns>
	public object SyncRoot => _list.SyncRoot;

	internal bool ReadOnly
	{
		get
		{
			return _readOnly;
		}
		set
		{
			_readOnly = value;
		}
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.OidCollection" /> class.</summary>
	public OidCollection()
	{
		_list = new ArrayList();
	}

	/// <summary>Copies the <see cref="T:System.Security.Cryptography.OidCollection" /> object into an array.</summary>
	/// <param name="array">The array to copy the <see cref="T:System.Security.Cryptography.OidCollection" /> object to.</param>
	/// <param name="index">The location where the copy operation starts.</param>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="array" /> cannot be a multidimensional array.-or-The length of <paramref name="array" /> is an invalid offset length.</exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="array" /> is null.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The value of <paramref name="index" /> is out range.</exception>
	void ICollection.CopyTo(Array array, int index)
	{
		_list.CopyTo(array, index);
	}

	/// <summary>Returns an <see cref="T:System.Security.Cryptography.OidEnumerator" /> object that can be used to navigate the <see cref="T:System.Security.Cryptography.OidCollection" /> object.</summary>
	/// <returns>An <see cref="T:System.Security.Cryptography.OidEnumerator" /> object that can be used to navigate the collection.</returns>
	IEnumerator IEnumerable.GetEnumerator()
	{
		return new OidEnumerator(this);
	}

	/// <summary>Adds an <see cref="T:System.Security.Cryptography.Oid" /> object to the <see cref="T:System.Security.Cryptography.OidCollection" /> object.</summary>
	/// <returns>The index of the added <see cref="T:System.Security.Cryptography.Oid" /> object.</returns>
	/// <param name="oid">The <see cref="T:System.Security.Cryptography.Oid" /> object to add to the collection.</param>
	public int Add(Oid oid)
	{
		return (!_readOnly) ? _list.Add(oid) : 0;
	}

	/// <summary>Copies the <see cref="T:System.Security.Cryptography.OidCollection" /> object into an array.</summary>
	/// <param name="array">The array to copy the <see cref="T:System.Security.Cryptography.OidCollection" /> object into.</param>
	/// <param name="index">The location where the copy operation starts.</param>
	public void CopyTo(Oid[] array, int index)
	{
		_list.CopyTo(array, index);
	}

	/// <summary>Returns an <see cref="T:System.Security.Cryptography.OidEnumerator" /> object that can be used to navigate the <see cref="T:System.Security.Cryptography.OidCollection" /> object.</summary>
	/// <returns>An <see cref="T:System.Security.Cryptography.OidEnumerator" /> object.</returns>
	public OidEnumerator GetEnumerator()
	{
		return new OidEnumerator(this);
	}

	internal OidCollection ReadOnlyCopy()
	{
		OidCollection oidCollection = new OidCollection();
		foreach (Oid item in _list)
		{
			oidCollection.Add(item);
		}
		oidCollection._readOnly = true;
		return oidCollection;
	}
}
