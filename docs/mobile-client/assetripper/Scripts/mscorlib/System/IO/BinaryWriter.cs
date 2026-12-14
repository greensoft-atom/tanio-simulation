using System.Runtime.InteropServices;
using System.Text;
using Mono.Security;

namespace System.IO;

/// <summary>Writes primitive types in binary to a stream and supports writing strings in a specific encoding.</summary>
/// <filterpriority>2</filterpriority>
[Serializable]
[ComVisible(true)]
public class BinaryWriter : IDisposable
{
	/// <summary>Specifies a <see cref="T:System.IO.BinaryWriter" /> with no backing store.</summary>
	/// <filterpriority>1</filterpriority>
	public static readonly BinaryWriter Null = new BinaryWriter();

	/// <summary>Holds the underlying stream.</summary>
	protected Stream OutStream;

	private Encoding m_encoding;

	private byte[] buffer;

	private bool disposed;

	private byte[] stringBuffer;

	private int maxCharsPerRound;

	/// <summary>Gets the underlying stream of the <see cref="T:System.IO.BinaryWriter" />.</summary>
	/// <returns>The underlying stream associated with the BinaryWriter.</returns>
	/// <filterpriority>1</filterpriority>
	public virtual Stream BaseStream => OutStream;

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.BinaryWriter" /> class that writes to a stream.</summary>
	protected BinaryWriter()
		: this(Stream.Null, Encoding.UTF8UnmarkedUnsafe)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.BinaryWriter" /> class based on the supplied stream and using UTF-8 as the encoding for strings.</summary>
	/// <param name="output">The output stream. </param>
	/// <exception cref="T:System.ArgumentException">The stream does not support writing, or the stream is already closed. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="output" /> is null. </exception>
	public BinaryWriter(Stream output)
		: this(output, Encoding.UTF8UnmarkedUnsafe)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.IO.BinaryWriter" /> class based on the supplied stream and a specific character encoding.</summary>
	/// <param name="output">The supplied stream. </param>
	/// <param name="encoding">The character encoding. </param>
	/// <exception cref="T:System.ArgumentException">The stream does not support writing, or the stream is already closed. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="output" /> or <paramref name="encoding" /> is null. </exception>
	public BinaryWriter(Stream output, Encoding encoding)
	{
		if (output == null)
		{
			throw new ArgumentNullException("output");
		}
		if (encoding == null)
		{
			throw new ArgumentNullException("encoding");
		}
		if (!output.CanWrite)
		{
			throw new ArgumentException(Locale.GetText("Stream does not support writing or already closed."));
		}
		OutStream = output;
		m_encoding = encoding;
		buffer = new byte[16];
	}

	/// <summary>Releases the unmanaged resources used by the <see cref="T:System.IO.BinaryWriter" /> and optionally releases the managed resources.</summary>
	void IDisposable.Dispose()
	{
		Dispose(disposing: true);
	}

	/// <summary>Closes the current <see cref="T:System.IO.BinaryWriter" /> and the underlying stream.</summary>
	/// <filterpriority>1</filterpriority>
	public virtual void Close()
	{
		Dispose(disposing: true);
	}

	/// <summary>Releases the unmanaged resources used by the <see cref="T:System.IO.BinaryWriter" /> and optionally releases the managed resources.</summary>
	/// <param name="disposing">true to release both managed and unmanaged resources; false to release only unmanaged resources. </param>
	protected virtual void Dispose(bool disposing)
	{
		if (disposing && OutStream != null)
		{
			OutStream.Close();
		}
		buffer = null;
		m_encoding = null;
		disposed = true;
	}

	/// <summary>Clears all buffers for the current writer and causes any buffered data to be written to the underlying device.</summary>
	/// <filterpriority>1</filterpriority>
	public virtual void Flush()
	{
		OutStream.Flush();
	}

	/// <summary>Sets the position within the current stream.</summary>
	/// <returns>The position with the current stream.</returns>
	/// <param name="offset">A byte offset relative to <paramref name="origin" />. </param>
	/// <param name="origin">A field of <see cref="T:System.IO.SeekOrigin" /> indicating the reference point from which the new position is to be obtained. </param>
	/// <exception cref="T:System.IO.IOException">The file pointer was moved to an invalid location. </exception>
	/// <exception cref="T:System.ArgumentException">The <see cref="T:System.IO.SeekOrigin" /> value is invalid. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual long Seek(int offset, SeekOrigin origin)
	{
		return OutStream.Seek(offset, origin);
	}

	/// <summary>Writes a one-byte Boolean value to the current stream, with 0 representing false and 1 representing true.</summary>
	/// <param name="value">The Boolean value to write (0 or 1). </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(bool value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		buffer[0] = (byte)(value ? 1u : 0u);
		OutStream.Write(buffer, 0, 1);
	}

	/// <summary>Writes an unsigned byte to the current stream and advances the stream position by one byte.</summary>
	/// <param name="value">The unsigned byte to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(byte value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		OutStream.WriteByte(value);
	}

	/// <summary>Writes a byte array to the underlying stream.</summary>
	/// <param name="buffer">A byte array containing the data to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="buffer" /> is null. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(byte[] buffer)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		if (buffer == null)
		{
			throw new ArgumentNullException("buffer");
		}
		OutStream.Write(buffer, 0, buffer.Length);
	}

	/// <summary>Writes a region of a byte array to the current stream.</summary>
	/// <param name="buffer">A byte array containing the data to write. </param>
	/// <param name="index">The starting point in <paramref name="buffer" /> at which to begin writing. </param>
	/// <param name="count">The number of bytes to write. </param>
	/// <exception cref="T:System.ArgumentException">The buffer length minus <paramref name="index" /> is less than <paramref name="count" />. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="buffer" /> is null. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> or <paramref name="count" /> is negative. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(byte[] buffer, int index, int count)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		if (buffer == null)
		{
			throw new ArgumentNullException("buffer");
		}
		OutStream.Write(buffer, index, count);
	}

	/// <summary>Writes a Unicode character to the current stream and advances the current position of the stream in accordance with the Encoding used and the specific characters being written to the stream.</summary>
	/// <param name="ch">The non-surrogate, Unicode character to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="ch" /> is a single surrogate character.</exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(char ch)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		char[] chars = new char[1] { ch };
		byte[] bytes = m_encoding.GetBytes(chars, 0, 1);
		OutStream.Write(bytes, 0, bytes.Length);
	}

	/// <summary>Writes a character array to the current stream and advances the current position of the stream in accordance with the Encoding used and the specific characters being written to the stream.</summary>
	/// <param name="chars">A character array containing the data to write. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="chars" /> is null. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(char[] chars)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		if (chars == null)
		{
			throw new ArgumentNullException("chars");
		}
		byte[] bytes = m_encoding.GetBytes(chars, 0, chars.Length);
		OutStream.Write(bytes, 0, bytes.Length);
	}

	/// <summary>Writes a section of a character array to the current stream, and advances the current position of the stream in accordance with the Encoding used and perhaps the specific characters being written to the stream.</summary>
	/// <param name="chars">A character array containing the data to write. </param>
	/// <param name="index">The starting point in <paramref name="chars" /> from which to begin writing. </param>
	/// <param name="count">The number of characters to write. </param>
	/// <exception cref="T:System.ArgumentException">The buffer length minus <paramref name="index" /> is less than <paramref name="count" />. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="chars" /> is null. </exception>
	/// <exception cref="T:System.ArgumentOutOfRangeException">
	///   <paramref name="index" /> or <paramref name="count" /> is negative. </exception>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(char[] chars, int index, int count)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		if (chars == null)
		{
			throw new ArgumentNullException("chars");
		}
		byte[] bytes = m_encoding.GetBytes(chars, index, count);
		OutStream.Write(bytes, 0, bytes.Length);
	}

	/// <summary>Writes a decimal value to the current stream and advances the stream position by sixteen bytes.</summary>
	/// <param name="value">The decimal value to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public unsafe virtual void Write(decimal value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		byte* ptr = (byte*)(&value);
		if (BitConverter.IsLittleEndian)
		{
			for (int i = 0; i < 16; i++)
			{
				if (i < 4)
				{
					buffer[i + 12] = ptr[i];
				}
				else if (i < 8)
				{
					buffer[i + 4] = ptr[i];
				}
				else if (i < 12)
				{
					buffer[i - 8] = ptr[i];
				}
				else
				{
					buffer[i - 8] = ptr[i];
				}
			}
		}
		else
		{
			for (int j = 0; j < 16; j++)
			{
				if (j < 4)
				{
					buffer[15 - j] = ptr[j];
				}
				else if (j < 8)
				{
					buffer[15 - j] = ptr[j];
				}
				else if (j < 12)
				{
					buffer[11 - j] = ptr[j];
				}
				else
				{
					buffer[19 - j] = ptr[j];
				}
			}
		}
		OutStream.Write(buffer, 0, 16);
	}

	/// <summary>Writes an eight-byte floating-point value to the current stream and advances the stream position by eight bytes.</summary>
	/// <param name="value">The eight-byte floating-point value to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(double value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		OutStream.Write(BitConverterLE.GetBytes(value), 0, 8);
	}

	/// <summary>Writes a two-byte signed integer to the current stream and advances the stream position by two bytes.</summary>
	/// <param name="value">The two-byte signed integer to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(short value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		buffer[0] = (byte)value;
		buffer[1] = (byte)(value >> 8);
		OutStream.Write(buffer, 0, 2);
	}

	/// <summary>Writes a four-byte signed integer to the current stream and advances the stream position by four bytes.</summary>
	/// <param name="value">The four-byte signed integer to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(int value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		buffer[0] = (byte)value;
		buffer[1] = (byte)(value >> 8);
		buffer[2] = (byte)(value >> 16);
		buffer[3] = (byte)(value >> 24);
		OutStream.Write(buffer, 0, 4);
	}

	/// <summary>Writes an eight-byte signed integer to the current stream and advances the stream position by eight bytes.</summary>
	/// <param name="value">The eight-byte signed integer to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(long value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		int num = 0;
		int num2 = 0;
		while (num < 8)
		{
			buffer[num] = (byte)(value >> num2);
			num++;
			num2 += 8;
		}
		OutStream.Write(buffer, 0, 8);
	}

	/// <summary>Writes a signed byte to the current stream and advances the stream position by one byte.</summary>
	/// <param name="value">The signed byte to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public virtual void Write(sbyte value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		buffer[0] = (byte)value;
		OutStream.Write(buffer, 0, 1);
	}

	/// <summary>Writes a four-byte floating-point value to the current stream and advances the stream position by four bytes.</summary>
	/// <param name="value">The four-byte floating-point value to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(float value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		OutStream.Write(BitConverterLE.GetBytes(value), 0, 4);
	}

	/// <summary>Writes a length-prefixed string to this stream in the current encoding of the <see cref="T:System.IO.BinaryWriter" />, and advances the current position of the stream in accordance with the encoding used and the specific characters being written to the stream.</summary>
	/// <param name="value">The value to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="value" /> is null. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	public virtual void Write(string value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		int byteCount = m_encoding.GetByteCount(value);
		Write7BitEncodedInt(byteCount);
		if (stringBuffer == null)
		{
			stringBuffer = new byte[512];
			maxCharsPerRound = 512 / m_encoding.GetMaxByteCount(1);
		}
		int num = 0;
		int num2 = value.Length;
		while (num2 > 0)
		{
			int num3 = ((num2 <= maxCharsPerRound) ? num2 : maxCharsPerRound);
			int bytes = m_encoding.GetBytes(value, num, num3, stringBuffer, 0);
			OutStream.Write(stringBuffer, 0, bytes);
			num += num3;
			num2 -= num3;
		}
	}

	/// <summary>Writes a two-byte unsigned integer to the current stream and advances the stream position by two bytes.</summary>
	/// <param name="value">The two-byte unsigned integer to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public virtual void Write(ushort value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		buffer[0] = (byte)value;
		buffer[1] = (byte)(value >> 8);
		OutStream.Write(buffer, 0, 2);
	}

	/// <summary>Writes a four-byte unsigned integer to the current stream and advances the stream position by four bytes.</summary>
	/// <param name="value">The four-byte unsigned integer to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public virtual void Write(uint value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		buffer[0] = (byte)value;
		buffer[1] = (byte)(value >> 8);
		buffer[2] = (byte)(value >> 16);
		buffer[3] = (byte)(value >> 24);
		OutStream.Write(buffer, 0, 4);
	}

	/// <summary>Writes an eight-byte unsigned integer to the current stream and advances the stream position by eight bytes.</summary>
	/// <param name="value">The eight-byte unsigned integer to write. </param>
	/// <exception cref="T:System.IO.IOException">An I/O error occurs. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <filterpriority>1</filterpriority>
	[CLSCompliant(false)]
	public virtual void Write(ulong value)
	{
		if (disposed)
		{
			throw new ObjectDisposedException("BinaryWriter", "Cannot write to a closed BinaryWriter");
		}
		int num = 0;
		int num2 = 0;
		while (num < 8)
		{
			buffer[num] = (byte)(value >> num2);
			num++;
			num2 += 8;
		}
		OutStream.Write(buffer, 0, 8);
	}

	/// <summary>Writes a 32-bit integer in a compressed format.</summary>
	/// <param name="value">The 32-bit integer to be written. </param>
	/// <exception cref="T:System.IO.EndOfStreamException">The end of the stream is reached. </exception>
	/// <exception cref="T:System.ObjectDisposedException">The stream is closed. </exception>
	/// <exception cref="T:System.IO.IOException">The stream is closed. </exception>
	protected void Write7BitEncodedInt(int value)
	{
		do
		{
			int num = (value >> 7) & 0x1FFFFFF;
			byte b = (byte)(value & 0x7F);
			if (num != 0)
			{
				b |= 0x80;
			}
			Write(b);
			value = num;
		}
		while (value != 0);
	}
}
