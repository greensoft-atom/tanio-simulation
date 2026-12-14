using System;
using System.Collections;
using System.Collections.Generic;
using System.Diagnostics;
using System.Runtime.CompilerServices;

namespace WebSocketSharp;

internal class PayloadData : IEnumerable, IEnumerable<byte>
{
	[CompilerGenerated]
	private sealed class _003CGetEnumerator_003Ec__Iterator2 : IDisposable, IEnumerator, IEnumerator<byte>
	{
		internal byte[] _003C_003C_0024_0024_003E_003E__0;

		internal int _003C_003C_0024_0024_003E_003E__1;

		internal byte _003Cb_003E__2;

		internal int _0024PC;

		internal byte _0024current;

		internal PayloadData _003C_003Ef__this;

		byte IEnumerator<byte>.Current
		{
			[DebuggerHidden]
			get
			{
				return System_002ECollections_002EGeneric_002EIEnumerator_003Cbyte_003E_002Eget_Current();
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
		private byte System_002ECollections_002EGeneric_002EIEnumerator_003Cbyte_003E_002Eget_Current()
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
				_003C_003C_0024_0024_003E_003E__0 = _003C_003Ef__this._data;
				_003C_003C_0024_0024_003E_003E__1 = 0;
				goto IL_0077;
			case 1u:
				{
					_003C_003C_0024_0024_003E_003E__1++;
					goto IL_0077;
				}
				IL_0077:
				if (_003C_003C_0024_0024_003E_003E__1 < _003C_003C_0024_0024_003E_003E__0.Length)
				{
					_003Cb_003E__2 = _003C_003C_0024_0024_003E_003E__0[_003C_003C_0024_0024_003E_003E__1];
					_0024current = _003Cb_003E__2;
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

	public const ulong MaxLength = 9223372036854775807uL;

	private byte[] _data;

	private long _extDataLength;

	private long _length;

	private bool _masked;

	internal long ExtensionDataLength
	{
		get
		{
			return _extDataLength;
		}
		set
		{
			_extDataLength = value;
		}
	}

	internal bool IncludesReservedCloseStatusCode => _length > 1 && _data.SubArray(0, 2).ToUInt16(ByteOrder.Big).IsReserved();

	public byte[] ApplicationData => (_extDataLength <= 0) ? _data : _data.SubArray(_extDataLength, _length - _extDataLength);

	public byte[] ExtensionData => (_extDataLength <= 0) ? new byte[0] : _data.SubArray(0L, _extDataLength);

	public bool IsMasked => _masked;

	public ulong Length => (ulong)_length;

	internal PayloadData()
	{
		_data = new byte[0];
	}

	internal PayloadData(byte[] data)
		: this(data, masked: false)
	{
	}

	internal PayloadData(byte[] data, bool masked)
	{
		_data = data;
		_masked = masked;
		_length = data.LongLength;
	}

	IEnumerator IEnumerable.GetEnumerator()
	{
		return GetEnumerator();
	}

	internal void Mask(byte[] key)
	{
		for (long num = 0L; num < _length; num++)
		{
			_data[num] ^= key[num % 4];
		}
		_masked = !_masked;
	}

	[DebuggerHidden]
	public IEnumerator<byte> GetEnumerator()
	{
		//yield-return decompiler failed: Could not find currentField
		_003CGetEnumerator_003Ec__Iterator2 obj = new _003CGetEnumerator_003Ec__Iterator2();
		obj._003C_003Ef__this = this;
		return obj;
	}

	public byte[] ToByteArray()
	{
		return _data;
	}

	public override string ToString()
	{
		return BitConverter.ToString(_data);
	}
}
