using UnityEngine;

public class Test : MonoBehaviour
{
	public Transform targetTr;

	private RectTransform thisTr;

	private Vector2 targetPos;

	private Vector2 localSize;

	private Vector2 parentSize;

	private void Start()
	{
		thisTr = GetComponent<RectTransform>();
		localSize = thisTr.rect.size / 2f;
		parentSize = base.transform.parent.GetComponent<RectTransform>().rect.size - localSize;
	}

	private void Update()
	{
		targetPos = Camera.main.WorldToScreenPoint(targetTr.position);
		if (targetPos.x > parentSize.x)
		{
			targetPos.x = parentSize.x;
		}
		else if (targetPos.x < localSize.x)
		{
			targetPos.x = localSize.x;
		}
		MonoBehaviour.print(targetPos.y);
		if (targetPos.y > parentSize.y)
		{
			MonoBehaviour.print(1);
			targetPos.y = parentSize.y;
		}
		else if (targetPos.y < localSize.y)
		{
			MonoBehaviour.print(2);
			targetPos.y = localSize.y;
		}
		thisTr.position = targetPos;
	}

	public float GetInputAngles(Vector2 pos)
	{
		float num = Vector2.Angle(Vector2.up, pos);
		MonoBehaviour.print(num);
		return num;
	}
}
