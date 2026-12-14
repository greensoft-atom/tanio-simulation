using System.Runtime.InteropServices;

namespace System.Security.Cryptography;

/// <summary>Converts a <see cref="T:System.Security.Cryptography.CryptoStream" /> from base 64.</summary>
[ComVisible(true)]
public class FromBase64Transform : IDisposable, ICryptoTransform
{
	private const byte TerminatorByte = 61;

	private FromBase64TransformMode mode;

	private byte[] accumulator;

	private int accPtr;

	private bool m_disposed;

	private byte[] lookupTable;

	/// <summary>Gets a value that indicates whether multiple blocks can be transformed.</summary>
	/// <returns>Always false.</returns>
	public bool CanTransformMultipleBlocks => false;

	/// <summary>Gets a value indicating whether the current transform can be reused.</summary>
	/// <returns>Always true.</returns>
	public virtual bool CanReuseTransform => true;

	/// <summary>Gets the input block size.</summary>
	/// <returns>The size of the input data blocks in bytes.</returns>
	public int InputBlockSize => 1;

	/// <summary>Gets the output block size.</summary>
	/// <returns>The size of the output data blocks in bytes.</returns>
	public int OutputBlockSize => 3;

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.FromBase64Transform" /> class.</summary>
	public FromBase64Transform()
		: this(FromBase64TransformMode.IgnoreWhiteSpaces)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.FromBase64Transform" /> class with the specified transformation mode.</summary>
	/// <param name="whitespaces">One of the <see cref="T:System.Security.Cryptography.FromBase64Transform" /> values. </param>
	public FromBase64Transform(FromBase64TransformMode whitespaces)
	{
		mode = whitespaces;
		accumulator = new byte[4];
		accPtr = 0;
		m_disposed = false;
	}

	/// <summary>Releases the unmanaged resources used by the <see cref="T:System.Security.Cryptography.FromBase64Transform" /> and optionally releases the managed resources.</summary>
	void IDisposable.Dispose()
	{
		Dispose(disposing: true);
		GC.SuppressFinalize(this);
	}

	/// <summary>Releases the unmanaged resources used by the <see cref="T:System.Security.Cryptography.FromBase64Transform" />.</summary>
	~FromBase64Transform()
	{
		Dispose(disposing: false);
	}

	/// <summary>Releases all resources used by the <see cref="T:System.Security.Cryptography.FromBase64Transform" />.</summary>
	public void Clear()
	{
		Dispose(disposing: true);
	}

	/// <summary>Releases the unmanaged resources used by the <see cref="T:System.Security.Cryptography.FromBase64Transform" /> and optionally releases the managed resources.</summary>
	/// <param name="disposing">true to release both managed and unmanaged resources; false to release only unmanaged resources. </param>
	protected virtual void Dispose(bool disposing)
	{
		if (!m_disposed)
		{
			if (accumulator != null)
			{
				Array.Clear(accumulator, 0, accumulator.Length);
			}
			if (disposing)
			{
				accumulator = null;
			}
			m_disposed = true;
		}
	}

	private byte lookup(byte input)
	{
		if (input >= lookupTable.Length)
		{
			throw new FormatException(Locale.GetText("Invalid character in a Base-64 string."));
		}
		byte b = lookupTable[input];
		if (b == byte.MaxValue)
		{
			throw new FormatException(Locale.GetText("Invalid character in a Base-64 string."));
		}
		return b;
	}

	private int ProcessBlock(byte[] output, int offset)
	{
		int num = 0;
		if (accumulator[3] == 61)
		{
			num++;
		}
		if (accumulator[2] == 61)
		{
			num++;
		}
		lookupTable = Base64Constants.DecodeTable;
		switch (num)
		{
		case 0:
		{
			int num2 = lookup(accumulator[0]);
			int num3 = lookup(accumulator[1]);
			int num4 = lookup(accumulator[2]);
			int num5 = lookup(accumulator[3]);
			output[offset++] = (byte)((num2 << 2) | (num3 >> 4));
			output[offset++] = (byte)((num3 << 4) | (num4 >> 2));
			output[offset] = (byte)((num4 << 6) | num5);
			break;
		}
		case 1:
		{
			int num2 = lookup(accumulator[0]);
			int num3 = lookup(accumulator[1]);
			int num4 = lookup(accumulator[2]);
			output[offset++] = (byte)((num2 << 2) | (num3 >> 4));
			output[offset] = (byte)((num3 << 4) | (num4 >> 2));
			break;
		}
		case 2:
		{
			int num2 = lookup(accumulator[0]);
			int num3 = lookup(accumulator[1]);
			output[offset] = (byte)((num2 << 2) | (num3 >> 4));
			break;
		}
		}
		return 3 - num;
	}

	private void CheckInputParameters(byte[] inputBuffer, int inputOffset, int inputCount)
	{
		if (inputBuffer == null)
		{
			throw new ArgumentNullException("inputBuffer");
		}
		if (inputOffset < 0)
		{
			throw new ArgumentOutOfRangeException("inputOffset", "< 0");
		}
		if (inputCount > inputBuffer.Length)
		{
			throw new OutOfMemoryException("inputCount " + Locale.GetText("Overflow"));
		}
		if (inputOffset > inputBuffer.Length - inputCount)
		{
			throw new ArgumentException("inputOffset", Locale.GetText("Overflow"));
		}
		if (inputCount < 0)
		{
			throw new OverflowException("inputCount < 0");
		}
	}

	/// <summary>Converts the specified region of the input byte array from base 64 and copies the result to the specified region of the output byte array.</summary>
	/// <returns>The number of bytes written.</returns>
	/// <param name="inputBuffer">The input to compute from base 64. </param>
	/// <param name="inputOffset">The offset into the input byte array from which to begin using data. </param>
	/// <param name="inputCount">The number of bytes in the input byte array to use as data. </param>
	/// <param name="outputBuffer">The output to which to write the result. </param>
	/// <param name="outputOffset">The offset into the output byte array from which to begin writing data. </param>
	/// <exception cref="T:System.ObjectDisposedException">The current <see cref="T:System.Security.Cryptography.FromBase64Transform" /> object has already been disposed. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="inputCount" /> uses an invalid value.-or-<paramref name="inputBuffer" /> has an invalid offset length.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="inputOffset" /> is out of range. This parameter requires a non-negative number.</exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="inputBuffer" /> is null.</exception>
	public int TransformBlock(byte[] inputBuffer, int inputOffset, int inputCount, byte[] outputBuffer, int outputOffset)
	{
		if (m_disposed)
		{
			throw new ObjectDisposedException("FromBase64Transform");
		}
		CheckInputParameters(inputBuffer, inputOffset, inputCount);
		if (outputBuffer == null || outputOffset < 0)
		{
			throw new FormatException("outputBuffer");
		}
		int num = 0;
		while (inputCount > 0)
		{
			if (accPtr < 4)
			{
				byte b = inputBuffer[inputOffset++];
				if (mode == FromBase64TransformMode.IgnoreWhiteSpaces)
				{
					if (!char.IsWhiteSpace((char)b))
					{
						accumulator[accPtr++] = b;
					}
				}
				else
				{
					accumulator[accPtr++] = b;
				}
			}
			if (accPtr == 4)
			{
				num += ProcessBlock(outputBuffer, outputOffset);
				outputOffset += 3;
				accPtr = 0;
			}
			inputCount--;
		}
		return num;
	}

	/// <summary>Converts the specified region of the specified byte array from base 64.</summary>
	/// <returns>The computed conversion.</returns>
	/// <param name="inputBuffer">The input to convert from base 64. </param>
	/// <param name="inputOffset">The offset into the byte array from which to begin using data. </param>
	/// <param name="inputCount">The number of bytes in the byte array to use as data. </param>
	/// <exception cref="T:System.ObjectDisposedException">The current <see cref="T:System.Security.Cryptography.FromBase64Transform" /> object has already been disposed. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="inputBuffer" /> has an invalid offset length.-or-<paramref name="inputCount" /> has an invalid value.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="inputOffset" /> is out of range. This parameter requires a non-negative number.</exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="inputBuffer" /> is null.</exception>
	public byte[] TransformFinalBlock(byte[] inputBuffer, int inputOffset, int inputCount)
	{
		if (m_disposed)
		{
			throw new ObjectDisposedException("FromBase64Transform");
		}
		CheckInputParameters(inputBuffer, inputOffset, inputCount);
		int num = 0;
		int num2 = 0;
		if (mode == FromBase64TransformMode.IgnoreWhiteSpaces)
		{
			int num3 = inputOffset;
			for (int i = 0; i < inputCount; i++)
			{
				if (char.IsWhiteSpace((char)inputBuffer[num3]))
				{
					num++;
				}
				num3++;
			}
			if (num == inputCount)
			{
				return new byte[0];
			}
			int num4 = inputOffset + inputCount - 1;
			int num5 = Math.Min(2, inputCount);
			while (num5 > 0)
			{
				char c = (char)inputBuffer[num4--];
				if (c == '=')
				{
					num2++;
					num5--;
				}
				else if (!char.IsWhiteSpace(c))
				{
					break;
				}
			}
		}
		else
		{
			if (inputBuffer[inputOffset + inputCount - 1] == 61)
			{
				num2++;
			}
			if (inputBuffer[inputOffset + inputCount - 2] == 61)
			{
				num2++;
			}
		}
		if (inputCount < 4 && num2 < 2)
		{
			if (accPtr > 2 && accumulator[3] == 61)
			{
				num2++;
			}
			if (accPtr > 1 && accumulator[2] == 61)
			{
				num2++;
			}
		}
		int num6 = (accPtr + inputCount - num >> 2) * 3 - num2;
		if (num6 <= 0)
		{
			return new byte[0];
		}
		byte[] array = new byte[num6];
		TransformBlock(inputBuffer, inputOffset, inputCount, array, 0);
		return array;
	}
}
