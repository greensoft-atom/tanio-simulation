using System.Runtime.InteropServices;

namespace System.Security.Cryptography;

/// <summary>Converts a <see cref="T:System.Security.Cryptography.CryptoStream" /> to base 64.</summary>
[ComVisible(true)]
public class ToBase64Transform : IDisposable, ICryptoTransform
{
	private const int inputBlockSize = 3;

	private const int outputBlockSize = 4;

	private bool m_disposed;

	/// <summary>Gets a value that indicates whether multiple blocks can be transformed.</summary>
	/// <returns>Always false.</returns>
	public bool CanTransformMultipleBlocks => false;

	/// <summary>Gets a value indicating whether the current transform can be reused.</summary>
	/// <returns>Always true.</returns>
	public virtual bool CanReuseTransform => true;

	/// <summary>Gets the input block size.</summary>
	/// <returns>The size of the input data blocks in bytes.</returns>
	public int InputBlockSize => 3;

	/// <summary>Gets the output block size.</summary>
	/// <returns>The size of the output data blocks in bytes.</returns>
	public int OutputBlockSize => 4;

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.ToBase64Transform" /> class. </summary>
	public ToBase64Transform()
	{
	}

	/// <summary>Releases the unmanaged resources used by the <see cref="T:System.Security.Cryptography.ToBase64Transform" />.</summary>
	void IDisposable.Dispose()
	{
		Dispose(disposing: true);
		GC.SuppressFinalize(this);
	}

	/// <summary>Releases the unmanaged resources used by the <see cref="T:System.Security.Cryptography.ToBase64Transform" />.</summary>
	~ToBase64Transform()
	{
		Dispose(disposing: false);
	}

	/// <summary>Releases all resources used by the <see cref="T:System.Security.Cryptography.ToBase64Transform" />.</summary>
	public void Clear()
	{
		Dispose(disposing: true);
	}

	/// <summary>Releases the unmanaged resources used by the <see cref="T:System.Security.Cryptography.ToBase64Transform" /> and optionally releases the managed resources.</summary>
	/// <param name="disposing">true to release both managed and unmanaged resources; false to release only unmanaged resources. </param>
	protected virtual void Dispose(bool disposing)
	{
		if (!m_disposed)
		{
			if (disposing)
			{
			}
			m_disposed = true;
		}
	}

	/// <summary>Converts the specified region of the input byte array to base 64 and copies the result to the specified region of the output byte array.</summary>
	/// <returns>The number of bytes written.</returns>
	/// <param name="inputBuffer">The input to compute to base 64. </param>
	/// <param name="inputOffset">The offset into the input byte array from which to begin using data. </param>
	/// <param name="inputCount">The number of bytes in the input byte array to use as data. </param>
	/// <param name="outputBuffer">The output to which to write the result. </param>
	/// <param name="outputOffset">The offset into the output byte array from which to begin writing data. </param>
	/// <exception cref="T:System.ObjectDisposedException">The current <see cref="T:System.Security.Cryptography.ToBase64Transform" /> object has already been disposed. </exception>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">The data size is not valid. </exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="inputBuffer" /> parameter contains an invalid offset length.-or-The <paramref name="inputCount" /> parameter contains an invalid value.</exception>
	/// <exception cref="T:System.ArgumentNullException">The <paramref name="inputBuffer" /> parameter is null.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The <paramref name="inputBuffer" /> parameter requires a non-negative number.</exception>
	public int TransformBlock(byte[] inputBuffer, int inputOffset, int inputCount, byte[] outputBuffer, int outputOffset)
	{
		if (m_disposed)
		{
			throw new ObjectDisposedException("TransformBlock");
		}
		if (inputBuffer == null)
		{
			throw new ArgumentNullException("inputBuffer");
		}
		if (outputBuffer == null)
		{
			throw new ArgumentNullException("outputBuffer");
		}
		if (inputCount < 0)
		{
			throw new ArgumentException("inputCount", "< 0");
		}
		if (inputCount > inputBuffer.Length)
		{
			throw new ArgumentException("inputCount", Locale.GetText("Overflow"));
		}
		if (inputOffset < 0)
		{
			throw new ArgumentOutOfRangeException("inputOffset", "< 0");
		}
		if (inputOffset > inputBuffer.Length - inputCount)
		{
			throw new ArgumentException("inputOffset", Locale.GetText("Overflow"));
		}
		if (outputOffset < 0)
		{
			throw new ArgumentOutOfRangeException("outputOffset", "< 0");
		}
		if (outputOffset > outputBuffer.Length - inputCount)
		{
			throw new ArgumentException("outputOffset", Locale.GetText("Overflow"));
		}
		InternalTransformBlock(inputBuffer, inputOffset, inputCount, outputBuffer, outputOffset);
		return OutputBlockSize;
	}

	internal static void InternalTransformBlock(byte[] inputBuffer, int inputOffset, int inputCount, byte[] outputBuffer, int outputOffset)
	{
		byte[] encodeTable = Base64Constants.EncodeTable;
		int num = inputBuffer[inputOffset];
		int num2 = inputBuffer[inputOffset + 1];
		int num3 = inputBuffer[inputOffset + 2];
		outputBuffer[outputOffset] = encodeTable[num >> 2];
		outputBuffer[outputOffset + 1] = encodeTable[((num << 4) & 0x30) | (num2 >> 4)];
		outputBuffer[outputOffset + 2] = encodeTable[((num2 << 2) & 0x3C) | (num3 >> 6)];
		outputBuffer[outputOffset + 3] = encodeTable[num3 & 0x3F];
	}

	/// <summary>Converts the specified region of the specified byte array to base 64.</summary>
	/// <returns>The computed base 64 conversion.</returns>
	/// <param name="inputBuffer">The input to convert to base 64. </param>
	/// <param name="inputOffset">The offset into the byte array from which to begin using data. </param>
	/// <param name="inputCount">The number of bytes in the byte array to use as data. </param>
	/// <exception cref="T:System.ObjectDisposedException">The current <see cref="T:System.Security.Cryptography.ToBase64Transform" /> object has already been disposed. </exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="inputBuffer" /> parameter contains an invalid offset length.-or-The <paramref name="inputCount" /> parameter contains an invalid value.</exception>
	/// <exception cref="T:System.ArgumentNullException">The <paramref name="inputBuffer" /> parameter is null.</exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">The <paramref name="inputBuffer" /> parameter requires a non-negative number.</exception>
	public byte[] TransformFinalBlock(byte[] inputBuffer, int inputOffset, int inputCount)
	{
		if (m_disposed)
		{
			throw new ObjectDisposedException("TransformFinalBlock");
		}
		if (inputBuffer == null)
		{
			throw new ArgumentNullException("inputBuffer");
		}
		if (inputCount < 0)
		{
			throw new ArgumentException("inputCount", "< 0");
		}
		if (inputOffset > inputBuffer.Length - inputCount)
		{
			throw new ArgumentException("inputCount", Locale.GetText("Overflow"));
		}
		if (inputCount > InputBlockSize)
		{
			throw new ArgumentOutOfRangeException(Locale.GetText("Invalid input length"));
		}
		return InternalTransformFinalBlock(inputBuffer, inputOffset, inputCount);
	}

	internal static byte[] InternalTransformFinalBlock(byte[] inputBuffer, int inputOffset, int inputCount)
	{
		int num = 3;
		int num2 = 4;
		int num3 = inputCount / num;
		int num4 = inputCount % num;
		byte[] array = new byte[(inputCount != 0) ? ((inputCount + 2) / num * num2) : 0];
		int num5 = 0;
		for (int i = 0; i < num3; i++)
		{
			InternalTransformBlock(inputBuffer, inputOffset, num, array, num5);
			inputOffset += num;
			num5 += num2;
		}
		byte[] encodeTable = Base64Constants.EncodeTable;
		switch (num4)
		{
		case 1:
		{
			int num6 = inputBuffer[inputOffset];
			array[num5] = encodeTable[num6 >> 2];
			array[num5 + 1] = encodeTable[(num6 << 4) & 0x30];
			array[num5 + 2] = 61;
			array[num5 + 3] = 61;
			break;
		}
		case 2:
		{
			int num6 = inputBuffer[inputOffset];
			int num7 = inputBuffer[inputOffset + 1];
			array[num5] = encodeTable[num6 >> 2];
			array[num5 + 1] = encodeTable[((num6 << 4) & 0x30) | (num7 >> 4)];
			array[num5 + 2] = encodeTable[(num7 << 2) & 0x3C];
			array[num5 + 3] = 61;
			break;
		}
		}
		return array;
	}
}
