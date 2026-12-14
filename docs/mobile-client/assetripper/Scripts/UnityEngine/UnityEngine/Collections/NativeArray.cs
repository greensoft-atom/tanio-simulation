using System;
using System.Collections;
using System.Collections.Generic;
using System.Diagnostics;

namespace UnityEngine.Collections;

[NativeContainer]
[NativeContainerSupportsMinMaxWriteRestriction]
[DebuggerDisplay("Length = {Length}")]
[DebuggerTypeProxy(typeof(NativeArrayDebugView<>))]
public struct NativeArray<T> : IDisposable, IEnumerable<T>, IEnumerable where T : struct
{
	public struct Enumerator(ref NativeArray<T> array) : IEnumerator<T>, IDisposable, IEnumerator
	{
		private NativeArray<T> array = array;

		private int index = -1;

		object IEnumerator.Current => Current;

		public T Current => array[index];

		public void Dispose()
		{
		}

		public bool MoveNext()
		{
			index++;
			return index < array.Length;
		}

		public void Reset()
		{
			index = -1;
		}
	}

	private IntPtr m_Buffer;

	private int m_Length;

	private int m_Stride;

	private readonly Allocator m_AllocatorLabel;

	public int Length => m_Length;

	public T this[int index]
	{
		get
		{
			if ((uint)index >= (uint)m_Length)
			{
				FailOutOfRangeError(index);
			}
			return UnsafeUtility.ReadArrayElement<T>(m_Buffer, index * m_Stride);
		}
		set
		{
			if ((uint)index >= (uint)m_Length)
			{
				FailOutOfRangeError(index);
			}
			UnsafeUtility.WriteArrayElement(m_Buffer, index * m_Stride, value);
		}
	}

	public NativeArray(int length, Allocator allocMode)
	{
		Allocate(length, allocMode, out this);
	}

	public NativeArray(T[] array, Allocator allocMode)
	{
		if (array == null)
		{
			throw new ArgumentNullException("array");
		}
		Allocate(array.Length, allocMode, out this);
		FromArray(array);
	}

	internal NativeArray(IntPtr dataPointer, int length)
		: this(dataPointer, length, Allocator.None)
	{
	}

	internal NativeArray(IntPtr dataPointer, int length, int stride, AtomicSafetyHandle safety, Allocator allocMode)
	{
		m_Buffer = dataPointer;
		m_Length = length;
		m_Stride = stride;
		m_AllocatorLabel = allocMode;
	}

	private NativeArray(IntPtr dataPointer, int length, Allocator allocMode)
	{
		if (dataPointer == IntPtr.Zero)
		{
			throw new ArgumentOutOfRangeException("dataPointer", "Pointer must not be zero");
		}
		if (length < 0)
		{
			throw new ArgumentOutOfRangeException("length", "Length must be >= 0");
		}
		m_Buffer = dataPointer;
		m_Length = length;
		m_Stride = UnsafeUtility.SizeOf<T>();
		m_AllocatorLabel = allocMode;
	}

	public void Dispose()
	{
		UnsafeUtility.Free(m_Buffer, m_AllocatorLabel);
		m_Buffer = IntPtr.Zero;
		m_Length = 0;
	}

	public IntPtr GetUnsafeReadBufferPtr()
	{
		return m_Buffer;
	}

	public IntPtr GetUnsafeWriteBufferPtr()
	{
		return m_Buffer;
	}

	public void FromArray(T[] array)
	{
		if (Length != array.Length)
		{
			throw new ArgumentException("Array length does not match the length of this instance");
		}
		for (int i = 0; i < Length; i++)
		{
			UnsafeUtility.WriteArrayElement(m_Buffer, i * m_Stride, array[i]);
		}
	}

	public T[] ToArray()
	{
		T[] array = new T[Length];
		for (int i = 0; i < Length; i++)
		{
			array[i] = UnsafeUtility.ReadArrayElement<T>(m_Buffer, i * m_Stride);
		}
		return array;
	}

	private void FailOutOfRangeError(int index)
	{
		throw new IndexOutOfRangeException($"Index {index} is out of range of '{Length}' Length.");
	}

	private static void Allocate(int length, Allocator allocMode, out NativeArray<T> outArray)
	{
		if (allocMode <= Allocator.None)
		{
			throw new ArgumentOutOfRangeException("allocMode", "Allocator must be Temp, Job or Persistent");
		}
		if (length < 0)
		{
			throw new ArgumentOutOfRangeException("length", "Length must be >= 0");
		}
		long num = (long)UnsafeUtility.SizeOf<T>() * (long)length;
		if (num > int.MaxValue)
		{
			throw new ArgumentOutOfRangeException("length", "Length * sizeof(T) cannot exceed " + int.MaxValue + "bytes");
		}
		outArray = new NativeArray<T>(UnsafeUtility.Malloc((int)num, UnsafeUtility.AlignOf<T>(), allocMode), length, allocMode);
	}

	public IEnumerator<T> GetEnumerator()
	{
		return new Enumerator(ref this);
	}

	IEnumerator IEnumerable.GetEnumerator()
	{
		return GetEnumerator();
	}
}
