using System.Collections;

namespace System.Security.Cryptography;

/// <summary>Provides the ability to navigate through an <see cref="T:System.Security.Cryptography.OidCollection" /> object. This class cannot be inherited.</summary>
public sealed class OidEnumerator : IEnumerator
{
	private OidCollection _collection;

	private int _position;

	/// <summary>Gets the current <see cref="T:System.Security.Cryptography.Oid" /> object in an <see cref="T:System.Security.Cryptography.OidCollection" /> object.</summary>
	/// <returns>The current <see cref="T:System.Security.Cryptography.Oid" /> object.</returns>
	object IEnumerator.Current
	{
		get
		{
			if (_position < 0)
			{
				throw new ArgumentOutOfRangeException();
			}
			return _collection[_position];
		}
	}

	/// <summary>Gets the current <see cref="T:System.Security.Cryptography.Oid" /> object in an <see cref="T:System.Security.Cryptography.OidCollection" /> object.</summary>
	/// <returns>The current <see cref="T:System.Security.Cryptography.Oid" /> object in the collection.</returns>
	public Oid Current
	{
		get
		{
			if (_position < 0)
			{
				throw new ArgumentOutOfRangeException();
			}
			return _collection[_position];
		}
	}

	internal OidEnumerator(OidCollection collection)
	{
		_collection = collection;
		_position = -1;
	}

	/// <summary>Advances to the next <see cref="T:System.Security.Cryptography.Oid" /> object in an <see cref="T:System.Security.Cryptography.OidCollection" /> object.</summary>
	/// <returns>true, if the enumerator was successfully advanced to the next element; false, if the enumerator has passed the end of the collection.</returns>
	/// <exception cref="T:System.InvalidOperationException">The collection was modified after the enumerator was created.</exception>
	public bool MoveNext()
	{
		if (++_position < _collection.Count)
		{
			return true;
		}
		_position = _collection.Count - 1;
		return false;
	}

	/// <summary>Sets an enumerator to its initial position.</summary>
	/// <exception cref="T:System.InvalidOperationException">The collection was modified after the enumerator was created.</exception>
	public void Reset()
	{
		_position = -1;
	}
}
