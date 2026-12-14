using System;
using UnityEngine;

namespace DG.DemiLib;

[Serializable]
public struct Range(float min, float max)
{
	public float min = min;

	public float max = max;

	public float RandomWithin()
	{
		float num = max - min;
		return min + UnityEngine.Random.Range(0f, num);
	}
}
